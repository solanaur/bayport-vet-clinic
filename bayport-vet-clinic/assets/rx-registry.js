/**
 * Prescription registry (active/archived, print, dispense) for the Consultations module.
 */
window.initBayportRxRegistry = function initBayportRxRegistry(options) {
  const opts = options || {};
  const id = (key, fallback) => opts[key] || fallback;
  const activeSection = document.getElementById(id("activeSectionId", "rxReg_activeSection"));
  const archivedSection = document.getElementById(id("archivedSectionId", "rxReg_archivedSection"));
  const printedSection = document.getElementById(id("printedSectionId", "rxReg_printedSection"));
  const modalRoot = document.getElementById(id("modalRootId", "rxReg_modalRoot"));
  const issueBtn = document.getElementById(id("issueBtnId", "rxReg_issueBtn"));
  const role = typeof getRole === "function" ? getRole() : "";
  if (!activeSection || !archivedSection || !printedSection || !modalRoot) {
    console.warn("Bayport Rx registry: missing container elements");
    return { refresh: () => {}, openIssue: () => {} };
  }

    let selectedProducts = [];
    let currentTab = 'active';
    let expandedPrescriptions = new Set();
    const rxDateCollapse = new Map(); // dateKey -> collapsed
    if (issueBtn && (role === 'admin' || role === 'vet')) issueBtn.classList.remove('hidden');

    const RX_SEP = " \u00b7 ";
    function rxLineBullet(index) {
      const n = index + 1;
      if (n >= 1 && n <= 20) return String.fromCharCode(0x2460 + n - 1);
      return n + ".";
    }

    function rxDateKey(raw) {
      const s = String(raw || '').trim();
      if (!s) return 'unknown';
      return s.slice(0, 10);
    }

    function localDateKey(d = new Date()) {
      const y = d.getFullYear();
      const m = String(d.getMonth() + 1).padStart(2, '0');
      const day = String(d.getDate()).padStart(2, '0');
      return `${y}-${m}-${day}`;
    }

    function formatRxDateLabel(isoDate) {
      const key = rxDateKey(isoDate);
      if (key === 'unknown') return 'Unknown date';
      const todayKey = localDateKey();
      const yest = new Date();
      yest.setDate(yest.getDate() - 1);
      const yestKey = localDateKey(yest);
      if (key === todayKey) return 'Today';
      if (key === yestKey) return 'Yesterday';
      try {
        const d = new Date(key + 'T12:00:00');
        if (!Number.isNaN(d.getTime())) {
          return d.toLocaleDateString(undefined, {
            weekday: 'long',
            year: 'numeric',
            month: 'short',
            day: 'numeric',
          });
        }
      } catch (_) {}
      return key;
    }

    function isRxDateCollapsed(dateKey) {
      if (rxDateCollapse.has(dateKey)) return rxDateCollapse.get(dateKey);
      // Today starts open; previous dates start collapsed.
      return dateKey !== localDateKey();
    }

    window.toggleRxDateGroup = function(encodedDateKey) {
      const dateKey = decodeURIComponent(String(encodedDateKey || ''));
      rxDateCollapse.set(dateKey, !isRxDateCollapsed(dateKey));
      render();
    };

    function sortGroupsByDateDesc(groups) {
      return [...groups].sort((a, b) => {
        const byDate = String(b.date || '').localeCompare(String(a.date || ''));
        if (byDate !== 0) return byDate;
        return String(a.pet || '').localeCompare(String(b.pet || ''));
      });
    }

    function renderGroupsByDate(groups, renderCard) {
      const sorted = sortGroupsByDateDesc(groups);
      const byDate = new Map();
      sorted.forEach((g) => {
        const key = rxDateKey(g.date);
        if (!byDate.has(key)) byDate.set(key, []);
        byDate.get(key).push(g);
      });

      const parts = [];
      byDate.forEach((rows, dateKey) => {
        const label = formatRxDateLabel(dateKey);
        const count = rows.length;
        const groupCollapsed = isRxDateCollapsed(dateKey);
        const encodedDateKey = encodeURIComponent(dateKey);
        parts.push(`
          <div class="rxr-date-group">
            <button type="button" onclick="toggleRxDateGroup('${encodedDateKey}')">
              <span class="inline-flex items-center gap-2">
                <span class="tabular-nums w-3 text-[#737B89]">${groupCollapsed ? '+' : '−'}</span>
                ${label}
              </span>
              <span class="rxr-date-count">${count} prescription${count === 1 ? '' : 's'}</span>
            </button>
          </div>`);
        if (groupCollapsed) return;
        rows.forEach((g) => parts.push(renderCard(g)));
      });
      return parts.join('');
    }

    // Group prescriptions by pet, date, and prescriber
    function groupPrescriptions(prescriptions) {
      const groups = {};
      prescriptions.forEach(rx => {
        const key = `${rx.petId}_${rx.date}_${rx.prescriber}`;
        if (!groups[key]) {
          groups[key] = {
            id: rx.id,
            petId: rx.petId,
            pet: rx.pet,
            owner: rx.owner,
            date: rx.date,
            prescriber: rx.prescriber,
            prescriberLicenseNo: rx.prescriberLicenseNo,
            printedAt: rx.printedAt || null,
            printCount: rx.printCount || 0,
            dispensed: rx.dispensed,
            archived: rx.archived,
            products: []
          };
        }
        groups[key].products.push({
          id: rx.id,
          drug: rx.drug,
          dosage: rx.dosage,
          directions: rx.directions,
          dispenseQty: rx.dispenseQty,
          diagnosis: rx.diagnosis,
          daysSupply: rx.daysSupply,
          rxStatus: rx.rxStatus,
          owner: rx.owner,
          pet: rx.pet,
        });
        if ((rx.printCount || 0) > (groups[key].printCount || 0)) {
          groups[key].printCount = rx.printCount || 0;
        }
        if (rx.printedAt && (!groups[key].printedAt || String(rx.printedAt) > String(groups[key].printedAt))) {
          groups[key].printedAt = rx.printedAt;
        }
      });
      return Object.values(groups);
    }

    window.bayportRxSwitchTab = function(tab) {
      currentTab = tab;
      const tabActive = document.getElementById(id('tabActiveId','rxReg_tabActive'));
      const tabArchived = document.getElementById(id('tabArchivedId','rxReg_tabArchived'));
      const tabPrinted = document.getElementById(id('tabPrintedId','rxReg_tabPrinted'));
      function setTab(btn, active) {
        if (!btn) return;
        btn.classList.toggle('rxr-seg-active', active);
        btn.classList.toggle('rxr-seg-idle', !active);
        btn.setAttribute('aria-selected', active ? 'true' : 'false');
      }
      setTab(tabActive, tab === 'active');
      setTab(tabArchived, tab === 'archived');
      setTab(tabPrinted, tab === 'printed');
      activeSection.classList.toggle('hidden', tab !== 'active');
      archivedSection.classList.toggle('hidden', tab !== 'archived');
      printedSection.classList.toggle('hidden', tab !== 'printed');
    };

    window.togglePrescription = function(groupKey) {
      if (expandedPrescriptions.has(groupKey)) {
        expandedPrescriptions.delete(groupKey);
      } else {
        expandedPrescriptions.add(groupKey);
      }
      render();
    };

    function formatPrintedAt(val) {
      if (!val) return 'N/A';
      const s = String(val);
      return s.length >= 16 ? s.slice(0, 16).replace('T', ' ') : s.replace('T', ' ');
    }

    async function render(){
      try {
        const list = await repoListRx();
        const active = list.filter(r => !r.archived);
        const archived = list.filter(r => r.archived);
        
        const activeGroups = groupPrescriptions(active);
        const archivedGroups = groupPrescriptions(archived);
        
        // Render active prescriptions (compact with view button)
        if (activeGroups.length === 0) {
          activeSection.innerHTML = '<div class="rxr-empty">No active prescriptions</div>';
        } else {
          activeSection.innerHTML = renderGroupsByDate(activeGroups, (g) => {
            const groupKey = `${g.petId}_${g.date}_${g.prescriber}`;
            const isExpanded = expandedPrescriptions.has(groupKey);
            const statusBadge = g.dispensed
              ? '<span class="rxr-badge rxr-badge-done">Dispensed</span>'
              : '';
            return `
              <div class="rxr-card">
                <div class="rxr-card-body">
                  <div class="min-w-0 flex-1">
                    <div class="rxr-pet truncate">${g.pet || 'Unknown Pet'}</div>
                    <div class="rxr-badges">
                      ${statusBadge}
                      <span class="rxr-badge rxr-badge-status">${(g.products[0]?.rxStatus || 'SAVED')}</span>
                    </div>
                    <div class="rxr-meta">
                      <span>Owner <strong>${g.owner || 'N/A'}</strong></span>
                      <span>Date <strong>${g.date || 'N/A'}</strong></span>
                      <span>${g.products.length} medicine line${g.products.length === 1 ? '' : 's'}</span>
                      ${g.printCount ? `<span>Printed <strong>${g.printCount}x</strong></span>` : ''}
                    </div>
                    ${g.prescriberLicenseNo ? `<div class="rxr-license">Licensed No. ${g.prescriberLicenseNo}</div>` : ''}
                  </div>
                  <div class="rxr-actions">
                      <button type="button" onclick="togglePrescription('${groupKey}')" class="rxr-btn rxr-btn-ghost">${isExpanded ? 'Hide' : 'View'}</button>
                      <button type="button" onclick="printRxGroup('${groupKey}')" class="rxr-btn rxr-btn-primary">Print</button>
                      ${(role==='admin'||role==='vet') && (typeof canEditPrescriptionGroup !== 'function' || canEditPrescriptionGroup(g.products)) ? `<button type="button" onclick="editRxGroup('${groupKey}')" class="rxr-btn rxr-btn-secondary">Edit</button>` : ''}
                      ${role==='admin' && !g.dispensed ? `<button type="button" onclick="dispenseGroup('${groupKey}')" class="rxr-btn rxr-btn-secondary" title="Override: use POS for normal fulfillment">Dispense</button>`:''}
                      <button type="button" onclick="archiveGroup('${groupKey}')" class="rxr-btn rxr-btn-ghost" title="Move to Archived (can restore later)">Archive</button>
                      <button type="button" onclick="removeGroup('${groupKey}')" class="rxr-btn rxr-btn-danger" title="Permanently delete">
                        <svg class="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                          <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M19 7l-.867 12.142A2 2 0 0116.138 21H7.862a2 2 0 01-1.995-1.858L5 7m5 4v6m4-6v6m1-10V4a1 1 0 00-1-1h-4a1 1 0 00-1 1v3M4 7h16"></path>
                        </svg>
                      </button>
                    </div>
                </div>
                ${isExpanded ? `
                  <div class="rxr-expand">
                    <div class="rxr-expand-label">Medications (${g.products.length})</div>
                    ${g.products.map((p, idx) => `
                        <div class="rxr-med">
                          <div class="rxr-med-name">${rxLineBullet(idx)} ${p.drug || 'N/A'}${p.dosage ? ` <span style="font-weight:500;color:#737B89">${p.dosage}</span>` : ''}</div>
                          ${p.directions ? `<div class="rxr-med-sig">Sig: ${p.directions}</div>` : ''}
                          ${p.dispenseQty ? `<div class="rxr-med-sig">Disp: ${p.dispenseQty} piece(s)</div>` : ''}
                        </div>
                      `).join('')}
                  </div>
                ` : ''}
              </div>
            `;
          });
        }
        
        // Render archived prescriptions (compact)
        if (archivedGroups.length === 0) {
          archivedSection.innerHTML = '<div class="rxr-empty">No archived prescriptions yet.<br><span style="font-size:12px">Use Archive on a record to file it here (delete removes it permanently).</span></div>';
        } else {
          archivedSection.innerHTML = renderGroupsByDate(archivedGroups, (g) => {
            const groupKey = `${g.petId}_${g.date}_${g.prescriber}`;
            const isExpanded = expandedPrescriptions.has(groupKey);
            return `
              <div class="rxr-card">
                <div class="rxr-card-body">
                  <div class="min-w-0 flex-1">
                    <div class="rxr-pet truncate">${g.pet || 'Unknown Pet'}</div>
                    <div class="rxr-badges">
                      <span class="rxr-badge rxr-badge-archived">Archived</span>
                    </div>
                    <div class="rxr-meta">
                      <span>Owner <strong>${g.owner || 'N/A'}</strong></span>
                      <span>Date <strong>${g.date || 'N/A'}</strong></span>
                      <span>${g.products.length} medicine line${g.products.length === 1 ? '' : 's'}</span>
                    </div>
                  </div>
                  <div class="rxr-actions">
                      <button type="button" onclick="togglePrescription('${groupKey}')" class="rxr-btn rxr-btn-ghost">${isExpanded ? 'Hide' : 'View'}</button>
                      <button type="button" onclick="unarchiveGroup('${groupKey}')" class="rxr-btn rxr-btn-secondary">Unarchive</button>
                      <button type="button" onclick="removeGroup('${groupKey}')" class="rxr-btn rxr-btn-danger" title="Delete prescription">
                        <svg class="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                          <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M19 7l-.867 12.142A2 2 0 0116.138 21H7.862a2 2 0 01-1.995-1.858L5 7m5 4v6m4-6v6m1-10V4a1 1 0 00-1-1h-4a1 1 0 00-1 1v3M4 7h16"></path>
                        </svg>
                      </button>
                  </div>
                </div>
                ${isExpanded ? `
                  <div class="rxr-expand">
                    <div class="rxr-expand-label">Medications (${g.products.length})</div>
                    ${g.products.map((p, idx) => `
                        <div class="rxr-med">
                          <div class="rxr-med-name">${rxLineBullet(idx)} ${p.drug || 'N/A'}${p.dosage ? ` <span style="font-weight:500;color:#737B89">${p.dosage}</span>` : ''}</div>
                          ${p.directions ? `<div class="rxr-med-sig">Sig: ${p.directions}</div>` : ''}
                          ${p.dispenseQty ? `<div class="rxr-med-sig">Disp: ${p.dispenseQty} piece(s)</div>` : ''}
                        </div>
                      `).join('')}
                  </div>
                ` : ''}
              </div>
            `;
          });
        }

        const printedGroups = groupPrescriptions(list).filter(
          (g) => (g.printCount || 0) > 0 || g.printedAt
        );
        if (printedGroups.length === 0) {
          printedSection.innerHTML = '<div class="rxr-empty">No printed prescription records yet</div>';
        } else {
          printedSection.innerHTML = renderGroupsByDate(printedGroups, (g) => {
            const groupKey = `${g.petId}_${g.date}_${g.prescriber}`;
            const isExpanded = expandedPrescriptions.has(groupKey);
            return `
              <div class="rxr-card">
                <div class="rxr-card-body">
                  <div class="min-w-0 flex-1">
                    <div class="rxr-pet truncate">${g.pet || 'Unknown Pet'}</div>
                    <div class="rxr-badges">
                      <span class="rxr-badge rxr-badge-printed">Printed record</span>
                    </div>
                    <div class="rxr-meta">
                      <span>Owner <strong>${g.owner || 'N/A'}</strong></span>
                      <span>Rx date <strong>${g.date || 'N/A'}</strong></span>
                      <span>Last printed <strong>${formatPrintedAt(g.printedAt)}</strong></span>
                      <span>Printed <strong>${g.printCount || 1}x</strong></span>
                    </div>
                    <div class="rxr-license">Prescriber: ${g.prescriber || 'N/A'}${g.prescriberLicenseNo ? ` · Licensed No. ${g.prescriberLicenseNo}` : ''}</div>
                  </div>
                  <div class="rxr-actions">
                    <button type="button" onclick="togglePrescription('${groupKey}')" class="rxr-btn rxr-btn-ghost">${isExpanded ? 'Hide' : 'View'}</button>
                    <button type="button" onclick="printRxGroup('${groupKey}')" class="rxr-btn rxr-btn-primary">Reprint</button>
                  </div>
                </div>
                ${isExpanded ? `
                  <div class="rxr-expand">
                    <div class="rxr-expand-label">Medications (${g.products.length})</div>
                    ${g.products.map((p, idx) => `
                        <div class="rxr-med">
                          <div class="rxr-med-name">${rxLineBullet(idx)} ${p.drug || 'N/A'}${p.dosage ? ` <span style="font-weight:500;color:#737B89">${p.dosage}</span>` : ''}</div>
                          ${p.directions ? `<div class="rxr-med-sig">Sig: ${p.directions}</div>` : ''}
                          ${p.dispenseQty ? `<div class="rxr-med-sig">Disp: ${p.dispenseQty} piece(s)</div>` : ''}
                        </div>
                      `).join('')}
                  </div>
                ` : ''}
              </div>
            `;
          });
        }
      } catch(err) {
        console.error('Error rendering prescriptions:', err);
        activeSection.innerHTML = '<div class="text-center py-12 text-red-500"><p>Error loading prescriptions</p></div>';
      }
    }

    issueBtn?.addEventListener('click', () => openForm());

    function prescriberName() {
      try {
        return (
          (typeof getUserName === 'function' ? getUserName() : '') ||
          localStorage.getItem('userDisplayName') ||
          localStorage.getItem('username') ||
          'Vet'
        );
      } catch (_) {
        return 'Vet';
      }
    }

    async function savePadToApi(data, existingRxs) {
      const vetNotes =
        (typeof getClinicSettings === 'function' ? getClinicSettings().rxBlankTemplate : '') || '';
      const prescriber = data.prescriber || prescriberName();
      const licenseNo =
        data.prescriberLicenseNo ||
        (typeof resolveVetLicenseNo === 'function' ? await resolveVetLicenseNo(prescriber) : '');
      const petId = Number(data.petId);
      const lines = (data.lines || []).filter((l) => l.drug && String(l.drug).trim());
      if (!lines.length) throw new Error('Add at least one medicine on the prescription pad.');

      const saved = [];
      for (let i = 0; i < lines.length; i++) {
        const line = lines[i];
        const payload = {
          petId,
          pet: data.pet,
          owner: data.owner,
          drug: line.drug.trim(),
          dosage: line.dosage || null,
          directions: line.directions || (i === 0 ? null : 'As directed'),
          dispenseQty: line.dispenseQty != null && line.dispenseQty !== '' ? Number(line.dispenseQty) : null,
          diagnosis: null,
          daysSupply: i === 0 ? data.followUp || data.daysSupply || null : null,
          rxStatus: data.rxStatus || 'SAVED',
          vetNotes: i === 0 ? vetNotes || null : null,
          prescriber,
          prescriberLicenseNo: licenseNo || null,
          date: data.date,
          dispensed: false,
        };
        if (existingRxs && existingRxs[i] && existingRxs[i].id) {
          saved.push(await repoUpdateRx({ ...existingRxs[i], ...payload, id: existingRxs[i].id }));
        } else {
          saved.push(await repoCreateRx(payload));
        }
      }
      if (existingRxs) {
        for (let j = lines.length; j < existingRxs.length; j++) {
          await repoDeleteRx(existingRxs[j].id);
        }
      }
      return saved;
    }

    async function printPadPdf(data, existingRxs) {
      // Always persist current pad data so PDF matches the editor / records.
      const saved = await savePadToApi(data, existingRxs);
      const first = saved[0];
      if (!first?.id) throw new Error('Could not save prescription before printing.');
      const groupKey = `${first.petId}_${first.date}_${first.prescriber}`;
      const blob = await Api.rx.downloadPdf(first.id, groupKey);
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = `Prescription_${first.pet || 'Pet'}_${first.date}.pdf`;
      document.body.appendChild(link);
      link.click();
      link.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
      render();
    }

    async function openForm(prefillPetId, existingRxs) {
      if (typeof BayportRxPadEditor === 'undefined') {
        alert('Prescription pad editor failed to load. Refresh the page.');
        return;
      }
      const pets = await repoListPets();
      const pre =
        prefillPetId != null && Number.isFinite(Number(prefillPetId))
          ? Number(prefillPetId)
          : Number(new URLSearchParams(location.search).get('petId') || 0) || '';

      let initialData;
      if (existingRxs && existingRxs.length) {
        const first = existingRxs[0];
        initialData = BayportRxPadEditor.normalizeData({
          petId: first.petId,
          pet: first.pet,
          owner: first.owner,
          date: first.date,
          prescriber: first.prescriber,
          followUp: first.daysSupply,
          rxStatus: first.rxStatus,
          lines: existingRxs.map((r) => ({
            id: r.id,
            drug: r.drug,
            dosage: r.dosage,
            directions: r.directions,
            dispenseQty: r.dispenseQty,
          })),
        });
      } else {
        const pet = pets.find((p) => Number(p.id) === pre);
        let owner = pet?.owner || '';
        if (pre && typeof ownerForPet === 'function') {
          try {
            owner = (await ownerForPet(pre)) || owner;
          } catch (_) {}
        }
        let lastVaccinationText = '';
        if (pre && window.Api?.pets?.get) {
          try {
            const full = await Api.pets.get(pre);
            lastVaccinationText =
              typeof formatPetLastVaccination === 'function' ? formatPetLastVaccination(full) : '';
          } catch (_) {}
        }
        initialData = BayportRxPadEditor.normalizeData({
          petId: pre || '',
          pet: pet?.name || '',
          owner,
          date: new Date().toISOString().slice(0, 10),
          prescriber: prescriberName(),
          lastVaccinationText,
        });
      }

      BayportRxPadEditor.openModal(modalRoot, {
        pets,
        initialData,
        showPetPicker: !existingRxs,
        onSave: async (data) => {
          if (!data.owner?.trim()) {
            alert('Owner name is required.');
            return;
          }
          await savePadToApi(data, existingRxs);
          modalRoot.innerHTML = '';
          render();
          alert('Prescription saved.');
        },
        onPrint: async (data) => {
          if (!data.owner?.trim()) {
            alert('Owner name is required.');
            return;
          }
          await printPadPdf(data, existingRxs);
          modalRoot.innerHTML = '';
          render();
        },
        onClose: () => {
          modalRoot.innerHTML = '';
        },
      });
    }

    function closeModal() {
      modalRoot.innerHTML = '';
    }
    window.closeModal = closeModal;

    window.editRxGroup = async function editRxGroup(groupKey) {
      try {
        const list = await repoListRx();
        const groupRxs = list.filter(r => `${r.petId}_${r.date}_${r.prescriber}` === groupKey);
        if (!groupRxs.length) return alert('Prescription not found');
        if (typeof canEditPrescriptionGroup === 'function' && !canEditPrescriptionGroup(groupRxs)) {
          return alert('This prescription is complete and marked Done. Only incomplete records can be edited.');
        }
        await openForm(groupRxs[0].petId, groupRxs);
      } catch (e) {
        alert('Unable to edit: ' + (e.message || 'Unknown error'));
      }
    };

    async function dispenseGroup(groupKey) {
      if (!await window.bayportConfirm('Mark all products in this prescription as dispensed? This will automatically archive the prescription.')) return;
      try {
        const list = await repoListRx();
        const groupRxs = list.filter(r => `${r.petId}_${r.date}_${r.prescriber}` === groupKey && !r.dispensed);
        // Dispense all products
        await Promise.all(groupRxs.map(rx => repoDispenseRx(rx.id)));
        // Auto-archive after dispensing
        await Promise.all(groupRxs.map(rx => repoArchiveRx(rx.id, true)));
        render();
      } catch(err) {
        console.error('Error dispensing:', err);
        alert('Error marking as dispensed');
      }
    }
    
    async function printRxGroup(groupKey) {
      try {
        const list = await repoListRx();
        const groupRxs = list.filter(r => `${r.petId}_${r.date}_${r.prescriber}` === groupKey);
        if (groupRxs.length === 0) {
          alert('No prescriptions found for this group');
          return;
        }
        // Use first prescription ID and pass group key
        const firstId = groupRxs[0].id;
        const blob = await Api.rx.downloadPdf(firstId, groupKey);
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `Prescription_${groupRxs[0].pet}_${groupRxs[0].date}.pdf`;
        document.body.appendChild(link);
        link.click();
        link.remove();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
        render();
      } catch(err) {
        alert('Unable to generate PDF: ' + (err.message || 'Unexpected error'));
      }
    }
    
    async function archiveGroup(groupKey) {
      if (!await window.bayportConfirm('Archive this prescription? It will move to Archived and can be restored later.')) return;
      try {
        const list = await repoListRx();
        const groupRxs = list.filter(r => `${r.petId}_${r.date}_${r.prescriber}` === groupKey && !r.archived);
        if (!groupRxs.length) return alert('Prescription not found');
        await Promise.all(groupRxs.map(rx => repoArchiveRx(rx.id, true)));
        render();
      } catch (err) {
        console.error('Error archiving:', err);
        alert('Error archiving prescription');
      }
    }

    async function unarchiveGroup(groupKey) {
      try {
        const list = await repoListRx();
        const groupRxs = list.filter(r => `${r.petId}_${r.date}_${r.prescriber}` === groupKey && r.archived);
        await Promise.all(groupRxs.map(rx => repoArchiveRx(rx.id, false)));
        render();
      } catch(err) {
        console.error('Error unarchiving:', err);
        alert('Error unarchiving prescription');
      }
    }
    
    async function removeGroup(groupKey) {
      if (!await window.bayportConfirm('Permanently delete this prescription? This cannot be undone. Use Archive if you only want to file it away.')) return;
      try {
        const list = await repoListRx();
        const groupRxs = list.filter(r => `${r.petId}_${r.date}_${r.prescriber}` === groupKey);
        await Promise.all(groupRxs.map(rx => repoDeleteRx(rx.id)));
        render();
      } catch(err) {
        console.error('Error deleting:', err);
        alert('Error deleting prescription');
      }
    }
    
    async function printRx(id){
      try {
        const list = await repoListRx();
        const rx = list.find(r => r.id === id);
        if (!rx) {
          alert('Prescription not found');
          return;
        }
        const groupKey = `${rx.petId}_${rx.date}_${rx.prescriber}`;
        await printRxGroup(groupKey);
      } catch(err) {
        alert('Unable to generate PDF: ' + (err.message || 'Unexpected error'));
      }
    }

    window.printRxGroup = printRxGroup;
    window.dispenseGroup = dispenseGroup;
    window.archiveGroup = archiveGroup;
    window.removeGroup = removeGroup;
    window.unarchiveGroup = unarchiveGroup;
    window.printRx = printRx;

    render();

    if (opts.autoOpenIssueFromQuery !== false) {
      (async () => {
        try {
          const q = new URLSearchParams(window.location.search);
          if (q.get('issue') !== '1' || !q.get('petId')) return;
          if (role !== 'admin' && role !== 'vet') return;
          const u = new URL(window.location.href);
          u.searchParams.delete('petId');
          u.searchParams.delete('issue');
          const tail = u.searchParams.toString();
          history.replaceState({}, '', u.pathname + (tail ? '?' + tail : '') + u.hash);
          await openForm(Number(q.get('petId')));
        } catch (e) {
          console.error(e);
        }
      })();
    }

  return { refresh: render, openIssue: openForm };
};
