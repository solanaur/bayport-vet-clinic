const { app, BrowserWindow, ipcMain, shell, dialog } = require('electron');
const path = require('path');
const { pathToFileURL } = require('url');
const { spawn } = require('child_process');
const fs = require('fs');
const crypto = require('crypto');
const http = require('http');
const log = require('electron-log');
const { resolveJavaExecutable: lookupJavaExecutable } = require('./java-lookup');

// Prevent electron-log console transport from crashing with write EPIPE
// when stdout/stderr are closed (common in packaged / piped Electron launches).
['stdout', 'stderr'].forEach((name) => {
  const stream = process[name];
  if (stream && typeof stream.on === 'function') {
    stream.on('error', (err) => {
      if (err && err.code === 'EPIPE') return;
    });
  }
});
try {
  // File transport stays; console transport is the EPIPE source.
  if (log.transports && log.transports.console) {
    log.transports.console.level = false;
  }
} catch (_) {
  /* ignore */
}

// Determine if we're in development or production (packaged)
const isDev = !app.isPackaged;
// In dev: __dirname is desktop-shell/, FRONTEND_ROOT is parent (where HTML files are)
// In packaged: FRONTEND_ROOT is app install dir (where executable is, for data/)
const FRONTEND_ROOT = isDev ? path.resolve(__dirname, '..') : path.dirname(process.execPath);

// HTML files location - check multiple possible locations
let HTML_ROOT = FRONTEND_ROOT;
if (!isDev) {
  // Try multiple locations where files might be
  const possiblePaths = [
    path.dirname(process.execPath), // App root (where extraFiles puts them)
    path.join(path.dirname(process.execPath), 'resources', 'app'), // resources/app
    path.join(process.resourcesPath, 'app'), // Alternative resources path
    __dirname // Current directory (where main.js is)
  ];
  
  for (const testPath of possiblePaths) {
    if (fs.existsSync(path.join(testPath, 'index.html'))) {
      HTML_ROOT = testPath;
      log.info('Found HTML files at:', HTML_ROOT);
      break;
    }
  }
}

function searchForIndexHtml(rootDir, maxDepth = 4) {
  if (!rootDir) return null;
  const visited = new Set();
  const target = 'index.html';

  function walk(dir, depth) {
    if (!dir || depth < 0) return null;

    let real = dir;
    try {
      real = fs.realpathSync(dir);
    } catch {
      // ignore
    }
    if (visited.has(real)) return null;
    visited.add(real);

    const direct = path.join(dir, target);
    if (fs.existsSync(direct)) return direct;
    if (depth === 0) return null;

    const skip = new Set(['node_modules', 'runtime', 'bayport-backend', '.git', '.cursor']);
    let entries;
    try {
      entries = fs.readdirSync(dir, { withFileTypes: true });
    } catch {
      return null;
    }

    for (const ent of entries) {
      if (!ent.isDirectory()) continue;
      if (skip.has(ent.name)) continue;
      const found = walk(path.join(dir, ent.name), depth - 1);
      if (found) return found;
    }
    return null;
  }

  return walk(rootDir, maxDepth);
}
const BACKEND_DIR = isDev 
  ? path.resolve(__dirname, '..', 'bayport-backend')
  : FRONTEND_ROOT; // In packaged app, JAR is in app root (via extraFiles)
const JAR_PATH = isDev
  ? path.join(BACKEND_DIR, 'target', 'bayport-backend-0.0.1-SNAPSHOT.jar')
  : path.join(FRONTEND_ROOT, 'bayport-backend-0.0.1-SNAPSHOT.jar');
const DATA_DIR = isDev ? path.join(FRONTEND_ROOT, 'data') : path.join(app.getPath('userData'), 'data');

// Resolve embedded Java runtime directory
// On macOS, packaged apps are in .app bundles:
// - process.execPath = /Applications/App.app/Contents/MacOS/App
// - Resources are in Contents/Resources/
// On Windows, files are in the same directory as the executable
let EMBEDDED_JAVA_DIR;
if (isDev) {
  EMBEDDED_JAVA_DIR = path.join(__dirname, 'runtime');
} else {
  if (process.platform === 'darwin') {
    // macOS: runtime could be in Contents/Resources/runtime (extraResources) 
    // or in app root (extraFiles)
    const resourcesPath = process.resourcesPath || path.join(path.dirname(process.execPath), '..', 'Resources');
    const resourcesRuntime = path.join(resourcesPath, 'runtime');
    const appRoot = path.join(path.dirname(process.execPath), '..', '..');
    const appRootRuntime = path.join(appRoot, 'runtime');
    
    // Check both locations, prefer Resources (extraResources)
    if (fs.existsSync(resourcesRuntime)) {
      EMBEDDED_JAVA_DIR = resourcesRuntime;
    } else if (fs.existsSync(appRootRuntime)) {
      EMBEDDED_JAVA_DIR = appRootRuntime;
    } else {
      // Default to Resources location
      EMBEDDED_JAVA_DIR = resourcesRuntime;
    }
  } else {
    // Windows/Linux: runtime is in the same directory as executable (where extraFiles puts it)
    EMBEDDED_JAVA_DIR = path.join(FRONTEND_ROOT, 'runtime');
  }
}

let mainWindow;
let backendProcess = null;
let shuttingDown = false;
let applyingH2Restore = false;
let backendStartPromise = null;
let backendRestartAttempts = 0;
let healthMonitorTimer = null;
const BACKEND_PORT = 8080;
const BACKEND_URL = `http://localhost:${BACKEND_PORT}`;
const DESKTOP_API_BASE = `${BACKEND_URL}/api`;
const API_HEALTH_CHECK = `${DESKTOP_API_BASE}/health`;

function injectDesktopApiConfig() {
  if (!mainWindow || mainWindow.isDestroyed()) return;
  const script = `
    (function() {
      try {
        var base = ${JSON.stringify(DESKTOP_API_BASE)};
        window.BAYPORT_API_BASE = base;
        window.API_BASE = base;
        window.USE_API = true;
        localStorage.setItem('bayport_api_base', base);
        window.dispatchEvent(new Event('bayport-backend-ready'));
      } catch (e) { console.warn('desktop api inject', e); }
    })();
  `;
  mainWindow.webContents.executeJavaScript(script).catch((err) => {
    log.warn('Could not inject desktop API config:', err.message);
  });
}

function waitForBackendHealth(maxMs = 120000) {
  return new Promise((resolve, reject) => {
    const started = Date.now();
    let settled = false;
    const finish = (err) => {
      if (settled) return;
      settled = true;
      if (err) reject(err);
      else resolve();
    };
    const poll = () => {
      if (settled) return;
      const elapsed = Date.now() - started;
      if (elapsed > maxMs) {
        finish(new Error(`Backend failed to start within ${Math.round(maxMs / 1000)} seconds.\n\nCheck that Java 17+ is installed and port 8080 is available.`));
        return;
      }
      const req = http.get(API_HEALTH_CHECK, { timeout: 1500 }, (res) => {
        res.resume();
        if (res.statusCode === 200) {
          log.info(`Backend is ready! (took ${Math.round((Date.now() - started) / 1000)} seconds)`);
          finish();
          return;
        }
        setTimeout(poll, 300);
      });
      req.on('error', () => {
        if (!settled) setTimeout(poll, 300);
      });
      req.on('timeout', () => {
        req.destroy();
        if (!settled) setTimeout(poll, 300);
      });
    };
    poll();
  });
}

function stopHealthMonitor() {
  if (healthMonitorTimer) {
    clearInterval(healthMonitorTimer);
    healthMonitorTimer = null;
  }
}

function startHealthMonitor() {
  stopHealthMonitor();
  healthMonitorTimer = setInterval(() => {
    if (shuttingDown || applyingH2Restore || backendStartPromise) return;
    const req = http.get(API_HEALTH_CHECK, { timeout: 3000 }, (res) => {
      if (res.statusCode === 200) backendRestartAttempts = 0;
    });
    req.on('error', () => {
      if (!shuttingDown && !applyingH2Restore && !backendStartPromise) {
        log.warn('Backend health check failed while app is open — restarting…');
        restartBackend('health check failed').catch((err) => log.error(err.message));
      }
    });
    req.on('timeout', () => {
      req.destroy();
    });
  }, 20000);
}

function killBackendProcessSync() {
  if (!backendProcess) return;
  const proc = backendProcess;
  backendProcess = null;
  try {
    if (process.platform === 'win32') {
      spawn('taskkill', ['/pid', String(proc.pid), '/F', '/T']);
    } else {
      proc.kill('SIGTERM');
    }
  } catch (err) {
    log.warn('Could not kill backend process:', err.message);
  }
}

async function restartBackend(reason) {
  if (shuttingDown) return;
  if (backendStartPromise) return backendStartPromise;
  if (backendRestartAttempts >= 5) {
    log.error('Backend restart limit reached:', reason);
    if (mainWindow && !mainWindow.isDestroyed()) {
      dialog.showMessageBox(mainWindow, {
        type: 'error',
        title: 'Bayport Desktop',
        message:
          'The backend server stopped and could not be restarted automatically.\n\nPlease close and reopen Bayport Veterinary Clinic.',
      }).catch(() => {});
    }
    return;
  }
  backendRestartAttempts += 1;
  log.info(`Restarting backend (${reason}), attempt ${backendRestartAttempts}/5`);
  killBackendProcessSync();
  backendStartPromise = launchBackendProcess()
    .then(() => waitForBackendHealth())
    .then(() => {
      backendRestartAttempts = 0;
      injectDesktopApiConfig();
      if (mainWindow && !mainWindow.isDestroyed()) {
        mainWindow.webContents.send('bayport-backend-ready');
      }
      log.info('Backend restarted successfully');
    })
    .catch((err) => {
      log.error('Backend restart failed:', err.message);
    })
    .finally(() => {
      backendStartPromise = null;
    });
  return backendStartPromise;
}

function loadNamedEnv(fileName) {
  const envPath = path.join(DATA_DIR, fileName);
  const extra = {};
  if (!fs.existsSync(envPath)) return extra;
  try {
    for (const line of fs.readFileSync(envPath, 'utf8').split(/\r?\n/)) {
      const trimmed = line.trim();
      if (!trimmed || trimmed.startsWith('#')) continue;
      const idx = trimmed.indexOf('=');
      if (idx <= 0) continue;
      extra[trimmed.slice(0, idx).trim()] = trimmed.slice(idx + 1).trim();
    }
    if (Object.keys(extra).length) {
      log.info('Loaded ' + fileName + ':', Object.keys(extra).join(', '));
    }
  } catch (err) {
    log.warn('Could not read ' + fileName + ':', err.message);
  }
  return extra;
}

function loadMailEnv() {
  return loadNamedEnv('mail.env');
}

function ensureLocalSecrets() {
  const envPath = path.join(DATA_DIR, 'local.secrets.env');
  fs.mkdirSync(DATA_DIR, { recursive: true });
  if (!fs.existsSync(envPath)) {
    const body = [
      '# Generated on this computer. Keep this file private. Do not commit it.',
      'JWT_SECRET=' + crypto.randomBytes(48).toString('base64url'),
      'BAYPORT_DB_PASSWORD=' + crypto.randomBytes(24).toString('base64url'),
      'TOTP_ENCRYPTION_KEY=' + crypto.randomBytes(32).toString('base64url'),
      'BAYPORT_ADMIN_USER=R_Admin',
      'BAYPORT_ADMIN_PASSWORD=' + crypto.randomBytes(18).toString('base64url'),
      'BAYPORT_ADMIN_EMAIL=R_Admin@localhost',
      '',
    ].join('\n');
    fs.writeFileSync(envPath, body, { encoding: 'utf8', flag: 'wx' });
    log.info('Created local.secrets.env. Administrator username is R_Admin.');
    dialog.showMessageBoxSync({
      type: 'info',
      title: 'Bayport administrator',
      message: 'The administrator account is R_Admin.',
      detail: 'The password for this computer is in data/local.secrets.env under BAYPORT_ADMIN_PASSWORD. That file is not stored in git.',
    });
    return;
  }
  const text = fs.readFileSync(envPath, 'utf8');
  if (!/^TOTP_ENCRYPTION_KEY=\S+/m.test(text)) {
    fs.appendFileSync(envPath, '\nTOTP_ENCRYPTION_KEY=' + crypto.randomBytes(32).toString('base64url') + '\n');
    log.info('Added TOTP_ENCRYPTION_KEY to local.secrets.env');
  }
}

function ensureSmsEnvTemplate() {
  const envPath = path.join(DATA_DIR, 'sms.env');
  if (!fs.existsSync(envPath)) {
    const examplePath = path.join(FRONTEND_ROOT, 'sms.env.example');
    const body = fs.existsSync(examplePath)
      ? fs.readFileSync(examplePath, 'utf8')
      : [
          '# Paste a real Semaphore or Twilio key, set BAYPORT_SMS_ENABLED=true, then restart.',
          '# SMS stays off while the key is empty.',
          'BAYPORT_SMS_ENABLED=false',
          'BAYPORT_SMS_PROVIDER=semaphore',
          'BAYPORT_SMS_API_KEY=',
          'BAYPORT_SMS_API_SECRET=',
          'BAYPORT_SMS_SENDER=Bayport',
          'BAYPORT_SMS_ACCOUNT_SID=',
          'BAYPORT_SMS_ENDPOINT=',
          '',
        ].join('\n');
    fs.writeFileSync(envPath, body.endsWith('\n') ? body : `${body}\n`, { encoding: 'utf8' });
    log.info('Created data/sms.env. Add a Semaphore API key before texts can send.');
  }
  const text = fs.readFileSync(envPath, 'utf8');
  const enabledMatch = text.match(/^BAYPORT_SMS_ENABLED=(.*)$/m);
  const keyMatch = text.match(/^BAYPORT_SMS_API_KEY=(.*)$/m);
  const enabled = enabledMatch ? String(enabledMatch[1] || '').trim().toLowerCase() === 'true' : false;
  const hasKey = keyMatch ? String(keyMatch[1] || '').trim().length > 0 : false;
  if (!enabled || !hasKey) {
    log.warn(
      'SMS is not fully configured in data/sms.env. Reminder texts and SMS announcements stay off until ' +
        'BAYPORT_SMS_ENABLED=true and BAYPORT_SMS_API_KEY are set, then restart.'
    );
  }
}

function ensureMailEnvTemplate() {
  const envPath = path.join(DATA_DIR, 'mail.env');
  if (!fs.existsSync(envPath)) {
    const examplePath = path.join(FRONTEND_ROOT, 'mail.env.example');
    const body = fs.existsSync(examplePath)
      ? fs.readFileSync(examplePath, 'utf8')
      : [
          '# Copy clinic mailbox credentials here, then restart.',
          '# Gmail: enable 2FA, then create an App Password.',
          '',
          'SPRING_MAIL_HOST=smtp.gmail.com',
          'SPRING_MAIL_PORT=587',
          'SPRING_MAIL_USERNAME=your-clinic@gmail.com',
          'SPRING_MAIL_PASSWORD=',
          '',
        ].join('\n');
    fs.writeFileSync(envPath, body, { encoding: 'utf8' });
    log.info('Created data/mail.env from template. Add a Gmail App Password before email can send.');
  }
  const text = fs.readFileSync(envPath, 'utf8');
  const userMatch = text.match(/^SPRING_MAIL_USERNAME=(.*)$/m);
  const passMatch = text.match(/^SPRING_MAIL_PASSWORD=(.*)$/m);
  const username = userMatch ? String(userMatch[1] || '').trim() : '';
  const password = passMatch ? String(passMatch[1] || '').trim() : '';
  if (!username || !password) {
    log.warn(
      'Email is not fully configured in data/mail.env (missing username or App Password). ' +
        'OTP, reminders, and password-reset emails will not send until it is filled and the app is restarted.'
    );
  }
}

function launchBackendProcess() {
  return new Promise((resolve, reject) => {
    if (!fs.existsSync(JAR_PATH)) {
      reject(new Error(`Backend JAR not found at ${JAR_PATH}. Please build it first with: mvn clean package`));
      return;
    }

    ensureLocalSecrets();
    ensureMailEnvTemplate();
    ensureSmsEnvTemplate();
    log.info('Starting Spring Boot backend…');
    const javaPath = resolveJavaExecutable();
    if (javaPath !== 'java' && javaPath !== 'java.exe' && !fs.existsSync(javaPath)) {
      reject(new Error(`Java runtime not found at ${javaPath}. Install Java 17+ or run npm run build-runtime.`));
      return;
    }

    const normalizedDataDir = DATA_DIR.replace(/\\/g, '/');
    const dbPath = `${normalizedDataDir}/bayport-db`;
    const uploadPath = `${normalizedDataDir}/uploads`;

    backendProcess = spawn(javaPath, [
      '-Dlogging.level.org.hibernate.SQL=WARN',
      '-Dlogging.level.org.hibernate.orm.jdbc.bind=WARN',
      '-Dlogging.level.com.bayport=INFO',
      '-Dspring.jpa.show-sql=false',
      '-jar',
      JAR_PATH,
      '--spring.profiles.active=h2',
      `--spring.datasource.url=jdbc:h2:file:${dbPath};DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000`,
      `--bayport.upload-dir=${uploadPath}`,
    ], {
      cwd: FRONTEND_ROOT,
      stdio: ['ignore', 'pipe', 'pipe'],
      shell: false,
      env: {
        ...process.env,
        ...loadMailEnv(),
        ...loadNamedEnv('sms.env'),
        ...loadNamedEnv('local.secrets.env'),
        // Local Electron only. Packaged clinic installs keep Google Authenticator.
        ...(isDev ? { BAYPORT_DEV_BYPASS_LOGINS: 'true' } : {}),
      },
    });

    let backendOutput = '';
    let backendError = '';

    backendProcess.stdout.on('data', (data) => {
      const text = data.toString();
      backendOutput += text;
      log.info(`[Backend] ${text.trim()}`);
    });

    backendProcess.stderr.on('data', (data) => {
      const text = data.toString();
      backendError += text;
      log.error(`[Backend Error] ${text.trim()}`);
    });

    backendProcess.on('error', (err) => {
      log.error('Failed to start backend process:', err);
      reject(new Error(`Failed to start backend: ${err.message}`));
    });

    backendProcess.on('exit', (code, signal) => {
      log.warn(`Backend process exited (code=${code}, signal=${signal || 'none'})`);
      backendProcess = null;
      if (!shuttingDown && !applyingH2Restore) {
        restartBackend(`process exited (${code})`).catch((err) => log.error(err.message));
      }
      if (code !== 0 && code !== null) {
        log.error('Backend output:', backendOutput);
        log.error('Backend errors:', backendError);
      }
    });

    resolve();
  });
}

function startBackend() {
  return launchBackendProcess().then(() => waitForBackendHealth());
}

// Ensure data directory exists
if (!fs.existsSync(DATA_DIR)) {
  fs.mkdirSync(DATA_DIR, { recursive: true });
  fs.mkdirSync(path.join(DATA_DIR, 'uploads'), { recursive: true });
}

function devToolHomes() {
  if (!isDev) return [];
  const root = path.resolve(__dirname, '..', '..', '..', '.tools', 'jdk');
  if (!fs.existsSync(root)) return [];
  try {
    return fs.readdirSync(root, { withFileTypes: true })
      .filter((entry) => entry.isDirectory())
      .map((entry) => path.join(root, entry.name));
  } catch {
    return [];
  }
}

function resolveJavaExecutable() {
  const binary = process.platform === 'win32' ? 'java.exe' : 'java';
  const embeddedCandidates = [
    path.join(EMBEDDED_JAVA_DIR, 'bin', binary),
    process.resourcesPath && path.join(process.resourcesPath, 'runtime', 'bin', binary),
    path.join(path.dirname(process.execPath), '..', 'Resources', 'runtime', 'bin', binary),
    path.join(path.dirname(process.execPath), '..', '..', 'runtime', 'bin', binary),
  ].filter(Boolean);
  const embeddedJava = embeddedCandidates.find((candidate) => fs.existsSync(candidate)) || embeddedCandidates[0];
  const found = lookupJavaExecutable({
    platform: process.platform,
    env: process.env,
    embeddedJava,
    preferEmbedded: !isDev,
    toolHomes: devToolHomes(),
  });
  log.info('Using Java:', found);
  return found;
}

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1400,
    height: 900,
    minWidth: 1024,
    minHeight: 768,
    backgroundColor: '#f6f9f9',
    autoHideMenuBar: true,
    show: true, // Show immediately with loading screen
    icon: isDev ? path.join(__dirname, '..', 'assets', 'logo.png') : (process.platform === 'win32' 
      ? path.join(path.dirname(process.execPath), 'resources', 'app', 'assets', 'logo.png')
      : path.join(process.resourcesPath, 'assets', 'logo.png')),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      sandbox: true,
      webSecurity: false, // file:// UI must reach localhost API in desktop shell
      nodeIntegration: false,
      backgroundThrottling: false,
      spellcheck: false
    }
  });

  // Show loading screen immediately
  const loadingHTML = `
    <!DOCTYPE html>
    <html>
    <head>
      <meta charset="UTF-8">
      <title>Bayport Veterinary Clinic</title>
      <style>
        body {
          margin: 0;
          padding: 0;
          background: #f6f9f9;
          display: flex;
          justify-content: center;
          align-items: center;
          height: 100vh;
          font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif;
        }
        .loading-container {
          text-align: center;
        }
        .spinner {
          border: 4px solid #e5e7eb;
          border-top: 4px solid #0057b8;
          border-radius: 50%;
          width: 50px;
          height: 50px;
          animation: spin 1s linear infinite;
          margin: 0 auto 20px;
        }
        @keyframes spin {
          0% { transform: rotate(0deg); }
          100% { transform: rotate(360deg); }
        }
        h2 {
          color: #0057b8;
          margin: 0;
        }
        p {
          color: #6b7280;
          margin-top: 10px;
        }
      </style>
    </head>
    <body>
      <div class="loading-container">
        <div class="spinner"></div>
        <h2>Bayport Veterinary Clinic</h2>
        <p>Starting application...</p>
      </div>
    </body>
    </html>
  `;
  mainWindow.loadURL(`data:text/html;charset=utf-8,${encodeURIComponent(loadingHTML)}`);

  // Load frontend after backend is ready
  mainWindow.webContents.on('did-finish-load', injectDesktopApiConfig);
  startBackend()
    .then(() => {
      startHealthMonitor();
      const directIndex = path.join(HTML_ROOT, 'index.html');
      if (fs.existsSync(directIndex)) {
        mainWindow.loadURL(pathToFileURL(directIndex).href);
        log.info('Frontend loaded from:', directIndex);
        return;
      }

      // Packaged apps may place html under different subfolders; search common roots.
      const candidateRoots = [
        HTML_ROOT,
        FRONTEND_ROOT,
        app.getAppPath(),
        path.dirname(process.execPath),
        process.resourcesPath && path.join(process.resourcesPath, 'app'),
        process.resourcesPath && path.join(process.resourcesPath, 'app.asar.unpacked'),
      ].filter(Boolean);

      let foundPath = null;
      for (const root of candidateRoots) {
        foundPath = searchForIndexHtml(root, 4);
        if (foundPath) break;
      }

      if (!foundPath) {
        throw new Error(
          'Frontend file not found (index.html). Looked in common roots and recursively searched for index.html.\n' +
          `Direct expected: ${directIndex}\n` +
          `Roots: ${candidateRoots.join(', ')}`
        );
      }

      mainWindow.loadURL(pathToFileURL(foundPath).href);
      log.info('Frontend loaded from:', foundPath);

      // Add error handler for frontend loading issues
      mainWindow.webContents.on('did-fail-load', (event, errorCode, errorDescription, validatedURL) => {
          log.error('Failed to load frontend:', errorCode, errorDescription, validatedURL);
          if (errorCode !== -3) { // -3 is ERR_ABORTED, which we can ignore
            const errorHTML = `
              <!DOCTYPE html>
              <html>
              <head>
                <meta charset="UTF-8">
                <title>Bayport Veterinary Clinic - Loading Error</title>
                <style>
                  body {
                    margin: 0;
                    padding: 40px;
                    background: #f6f9f9;
                    font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif;
                  }
                  .error-container {
                    max-width: 600px;
                    margin: 0 auto;
                    background: white;
                    padding: 30px;
                    border-radius: 8px;
                    box-shadow: 0 2px 8px rgba(0,0,0,0.1);
                  }
                  h1 { color: #dc2626; margin-top: 0; }
                  pre { background: #f3f4f6; padding: 15px; border-radius: 4px; overflow-x: auto; }
                  .retry-btn {
                    background: #0057b8;
                    color: white;
                    padding: 10px 20px;
                    border: none;
                    border-radius: 5px;
                    cursor: pointer;
                    margin-top: 15px;
                  }
                  .retry-btn:hover { background: #1d4ed8; }
                </style>
              </head>
              <body>
                <div class="error-container">
                  <h1>Loading Error</h1>
                  <p>Failed to load the application:</p>
                  <pre>Error Code: ${errorCode}\n${errorDescription}\n\nURL: ${validatedURL}</pre>
                  <p><strong>Possible solutions:</strong></p>
                  <ul>
                    <li>Check that all files are properly installed</li>
                    <li>Try restarting the application</li>
                    <li>Check the log files for more details</li>
                  </ul>
                  <button class="retry-btn" onclick="location.reload()">Retry</button>
                </div>
              </body>
              </html>
            `;
            mainWindow.loadURL(`data:text/html;charset=utf-8,${encodeURIComponent(errorHTML)}`);
          }
      });
    })
    .catch((err) => {
      log.error('Failed to start backend:', err);
      const errorHTML = `
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="UTF-8">
          <title>Bayport Veterinary Clinic - Error</title>
          <style>
            body {
              margin: 0;
              padding: 40px;
              background: #f6f9f9;
              font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif;
            }
            .error-container {
              max-width: 600px;
              margin: 0 auto;
              background: white;
              padding: 30px;
              border-radius: 8px;
              box-shadow: 0 2px 8px rgba(0,0,0,0.1);
            }
            h1 { color: #dc2626; margin-top: 0; }
            pre { background: #f3f4f6; padding: 15px; border-radius: 4px; overflow-x: auto; white-space: pre-wrap; word-wrap: break-word; }
            .solution { background: #f0f9ff; padding: 15px; border-radius: 4px; margin-top: 15px; border-left: 4px solid #0057b8; }
            .solution h3 { margin-top: 0; color: #0057b8; }
          </style>
        </head>
        <body>
          <div class="error-container">
            <h1>⚠️ Backend Startup Error</h1>
            <p>Failed to start the backend server:</p>
            <pre>${err.message}</pre>
            <div class="solution">
              <h3>Solutions:</h3>
              <ol>
                <li><strong>Install Java 17+</strong><br>
                  Download from: <a href="https://adoptium.net/" target="_blank">https://adoptium.net/</a><br>
                  Choose "Temurin 17 LTS" and install it.
                </li>
                <li><strong>Check if Java is installed:</strong><br>
                  On Windows, open Command Prompt. On Mac, open Terminal. Type: <code>java -version</code><br>
                  You should see version 17 or higher.
                </li>
                <li><strong>Restart the application</strong> after installing Java.</li>
                <li><strong>Check port 8080:</strong> Make sure no other application is using port 8080.</li>
              </ol>
            </div>
            <p style="margin-top: 20px; color: #6b7280; font-size: 14px;">
              <strong>Note:</strong> This application requires Java 17 or higher to run. 
              The backend server must start before you can use the application.
            </p>
          </div>
        </body>
        </html>
      `;
      mainWindow.loadURL(`data:text/html;charset=utf-8,${encodeURIComponent(errorHTML)}`);
    });

  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    shell.openExternal(url);
    return { action: 'deny' };
  });

  mainWindow.on('closed', () => {
    mainWindow = null;
  });
}

app.whenReady().then(() => {
  createWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      shuttingDown = false;
      createWindow();
    }
  });
});

app.on('window-all-closed', () => {
  shuttingDown = true;
  stopHealthMonitor();
  // Kill backend process when app closes
  if (backendProcess) {
    log.info('Stopping backend process...');
    if (process.platform === 'win32') {
      spawn('taskkill', ['/pid', backendProcess.pid, '/F', '/T']);
    } else {
      backendProcess.kill('SIGTERM');
    }
    backendProcess = null;
  }
  
  if (process.platform !== 'darwin') {
    app.quit();
  }
});

app.on('before-quit', () => {
  shuttingDown = true;
  stopHealthMonitor();
  // Ensure backend is killed
  if (backendProcess) {
    if (process.platform === 'win32') {
      spawn('taskkill', ['/pid', backendProcess.pid, '/F', '/T']);
    } else {
      backendProcess.kill('SIGTERM');
    }
  }
});

ipcMain.handle('desktop:show-error', async (_evt, message) => {
  await dialog.showMessageBox({
    type: 'error',
    title: 'Bayport Desktop',
    message: message || 'Unknown error'
  });
  log.error(message);
});

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function removeLiveH2Files() {
  if (!fs.existsSync(DATA_DIR)) return;
  for (const name of fs.readdirSync(DATA_DIR)) {
    if (!name.startsWith('bayport-db.')) continue;
    try {
      fs.unlinkSync(path.join(DATA_DIR, name));
    } catch (err) {
      log.warn('Could not remove ' + name + ':', err.message);
    }
  }
}

function runH2RestoreTool(stagedZip) {
  return new Promise((resolve, reject) => {
    const javaPath = resolveJavaExecutable();
    // Spring Boot fat jar keeps H2 under BOOT-INF/lib — use PropertiesLauncher.
    const args = [
      `-Dloader.main=org.h2.tools.Restore`,
      '-cp',
      JAR_PATH,
      'org.springframework.boot.loader.launch.PropertiesLauncher',
      '-file',
      stagedZip,
      '-dir',
      DATA_DIR,
      '-db',
      'bayport-db',
    ];
    log.info('Applying H2 restore:', args.join(' '));
    const child = spawn(javaPath, args, {
      cwd: FRONTEND_ROOT,
      stdio: ['ignore', 'pipe', 'pipe'],
      shell: false,
    });
    let stderr = '';
    let stdout = '';
    child.stdout.on('data', (chunk) => {
      stdout += chunk.toString();
    });
    child.stderr.on('data', (chunk) => {
      stderr += chunk.toString();
    });
    child.on('error', reject);
    child.on('exit', (code) => {
      if (code === 0) {
        resolve();
        return;
      }
      const detail = (stderr || stdout).trim();
      reject(new Error(detail || ('H2 restore exited with code ' + code)));
    });
  });
}

ipcMain.handle('desktop:apply-h2-restore', async (_evt, pendingDir) => {
  const dir = typeof pendingDir === 'string' ? pendingDir.trim() : '';
  if (!dir) {
    return { ok: false, error: 'Missing restore folder.' };
  }
  const stagedZip = path.join(dir, 'database.zip');
  if (!fs.existsSync(stagedZip)) {
    return { ok: false, error: 'Staged restore file was not found.' };
  }

  applyingH2Restore = true;
  try {
    killBackendProcessSync();
    await sleep(1500);
    removeLiveH2Files();
    await runH2RestoreTool(stagedZip);
    try {
      fs.rmSync(dir, { recursive: true, force: true });
    } catch (err) {
      log.warn('Could not clear pending restore folder:', err.message);
    }

    backendRestartAttempts = 0;
    await launchBackendProcess();
    await waitForBackendHealth();
    injectDesktopApiConfig();

    if (mainWindow && !mainWindow.isDestroyed()) {
      const loginPath = path.join(HTML_ROOT, 'login.html');
      if (fs.existsSync(loginPath)) {
        mainWindow.loadURL(pathToFileURL(loginPath).href);
      } else {
        mainWindow.reload();
      }
    }
    return { ok: true };
  } catch (err) {
    log.error('Desktop H2 restore failed:', err);
    try {
      await launchBackendProcess();
      await waitForBackendHealth();
      injectDesktopApiConfig();
    } catch (restartErr) {
      log.error('Backend restart after failed restore:', restartErr.message);
    }
    return { ok: false, error: err.message || 'Restore did not finish.' };
  } finally {
    applyingH2Restore = false;
  }
});

ipcMain.handle('desktop:list-printers', async (evt) => {
  try {
    const win = BrowserWindow.fromWebContents(evt.sender);
    if (!win) return [];
    return await win.webContents.getPrintersAsync();
  } catch (err) {
    log.error('Unable to read printer list:', err);
    return [];
  }
});

ipcMain.handle('desktop:print-receipt', async (_evt, payload) => {
  const html = payload && typeof payload.html === 'string' ? payload.html : '';
  const requestedDeviceName = payload && typeof payload.deviceName === 'string' ? payload.deviceName : undefined;
  const silent = !!(payload && payload.silent);
  if (!html.trim()) {
    return { ok: false, error: 'Missing receipt content.' };
  }
  const printWindow = new BrowserWindow({
    show: false,
    width: 420,
    height: 900,
    webPreferences: {
      sandbox: true,
      contextIsolation: true,
      nodeIntegration: false
    }
  });
  try {
    await printWindow.loadURL(`data:text/html;charset=utf-8,${encodeURIComponent(html)}`);
    const printers = await printWindow.webContents.getPrintersAsync();
    const names = new Set((printers || []).map((p) => (p?.name || '').trim()).filter(Boolean));
    const autoPrinter = (printers || []).find((p) => p && p.isDefault) ||
      (printers || []).find((p) => /usb|thermal|receipt|pos|epson|tm-/i.test(String(p?.name || ''))) ||
      (printers || [])[0];
    const selectedDeviceName = requestedDeviceName && names.has(requestedDeviceName)
      ? requestedDeviceName
      : (autoPrinter?.name || undefined);
    const result = await new Promise((resolve) => {
      printWindow.webContents.print(
        {
          silent,
          printBackground: true,
          margins: { marginType: 'none' },
          pageSize: 'A4',
          deviceName: selectedDeviceName
        },
        (success, failureReason) => {
          if (success) resolve({ ok: true, deviceName: selectedDeviceName || null });
          else resolve({ ok: false, error: failureReason || 'Print failed.' });
        }
      );
    });
    return result;
  } catch (err) {
    log.error('Receipt print failed:', err);
    return { ok: false, error: err.message || 'Print failed.' };
  } finally {
    if (!printWindow.isDestroyed()) {
      printWindow.close();
    }
  }
});


