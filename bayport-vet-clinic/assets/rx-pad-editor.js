/**
 * Editable Bayport prescription pad (same layout as PDF). Type directly on the template.
 */
(function (g) {
  const CLINIC = {
    name: "BAYPORT VETERINARY CLINIC",
    address: "0383 Quirino, Ave Don Galo, Para\u00f1aque City",
    phone: "09686332940 / tel no. (02) 82548338",
    email: "bayport.vetclinic@gmail.com",
  };

  function rxBullet(index) {
    const n = index + 1;
    if (n >= 1 && n <= 20) return String.fromCharCode(0x2460 + n - 1);
    return n + ".";
  }

  function logoUrl() {
    try {
      return new URL("assets/logo.png", g.location.href).href;
    } catch (_) {
      return "assets/logo.png";
    }
  }

  function todayIso() {
    return new Date().toISOString().slice(0, 10);
  }

  function defaultLine() {
    return { drug: "", dosage: "", directions: "", dispenseQty: "" };
  }

  function normalizeData(raw) {
    const d = raw || {};
    return {
      petId: d.petId || "",
      pet: d.pet || "",
      owner: d.owner || "",
      date: d.date || todayIso(),
      prescriber: d.prescriber || "",
      prescriberLicenseNo: d.prescriberLicenseNo || "",
      lastVaccinationText: d.lastVaccinationText || "",
      followUp: d.followUp || d.daysSupply || "",
      rxStatus: d.rxStatus || "SAVED",
      lines: (d.lines && d.lines.length ? d.lines : [defaultLine()]).map((l) => ({
        id: l.id || null,
        drug: l.drug || "",
        dosage: l.dosage || "",
        directions: l.directions || l.sig || "",
        dispenseQty: l.dispenseQty != null && l.dispenseQty !== "" ? String(l.dispenseQty) : "",
      })),
    };
  }

  function medBlockHtml(idx, line) {
    const qty = line.dispenseQty ? line.dispenseQty : "";
    return `
      <div class="rx-pad-med-block" data-med-idx="${idx}">
        <button type="button" class="rx-pad-med-remove" title="Remove this medicine" aria-label="Remove medicine ${idx + 1}">&times;</button>
        <div class="rx-pad-med-row">
          <span class="rx-pad-bullet">${rxBullet(idx)}</span>
          <span class="rx-pad-med-wrap">
            <input type="text" class="rx-pad-med-name" data-field="drug" value="${escAttr(line.drug)}" placeholder="Medicine name" aria-label="Medicine ${idx + 1}" autocomplete="off">
          </span>
          <span class="rx-pad-hash" aria-hidden="true">#</span>
          <input type="text" class="rx-pad-med-qty" data-field="qty" value="${escAttr(qty)}" placeholder="1" aria-label="Quantity">
        </div>
        <div class="rx-pad-sig-row">
          <span>Sig:</span>
          <input type="text" class="rx-pad-sig" data-field="sig" value="${escAttr(line.directions)}" placeholder="Instructions" aria-label="Sig ${idx + 1}">
        </div>
      </div>`;
  }

  function escAttr(s) {
    return String(s ?? "")
      .replace(/&/g, "&amp;")
      .replace(/"/g, "&quot;")
      .replace(/</g, "&lt;");
  }

  function petOptionsHtml(pets, selectedId) {
    const list = Array.isArray(pets) ? pets : [];
    const hasSelected = list.some((p) => String(p.id) === String(selectedId));
    const placeholder = `<option value="" ${!hasSelected ? "selected" : ""} disabled>Select pet…</option>`;
    const options = list
      .map(
        (p) =>
          `<option value="${p.id}" ${String(p.id) === String(selectedId) ? "selected" : ""}>${escAttr(p.name)}${
            p.owner ? ` — ${escAttr(p.owner)}` : ""
          }</option>`
      )
      .join("");
    return placeholder + options;
  }

  function applyPetMeta(root, pet) {
    if (!root || !pet) return;
    const vaccWrap = root.querySelector("[data-rx-vacc-wrap]");
    const vaccText = root.querySelector('[data-field="lastVaccination"]');
    const vaccLine =
      typeof g.formatPetLastVaccination === "function"
        ? g.formatPetLastVaccination(pet)
        : "";
    if (vaccText) vaccText.textContent = vaccLine || "";
    if (vaccWrap) vaccWrap.classList.toggle("hidden", !vaccLine);
  }

  /** Clinic prescription paper only — no chrome controls. */
  function sheetHtml(data) {
    const medBlocks = data.lines.map((l, i) => medBlockHtml(i, l)).join("");
    return `
      <article class="rx-pad-sheet" data-rx-pad-sheet>
        <header class="rx-pad-header">
          <img src="${logoUrl()}" alt="" class="rx-pad-logo" width="82" height="82">
          <div class="rx-pad-clinic-block">
            <h1>${CLINIC.name}</h1>
            <p>${CLINIC.address}</p>
            <p>Contact No: ${CLINIC.phone}</p>
            <p>Email: ${CLINIC.email}</p>
          </div>
        </header>
        <hr class="rx-pad-rule">
        <div class="rx-pad-field-row">
          <label class="rx-pad-pet-label">Pet's Name:
            <span class="rx-pad-pet-wrap">
              <input type="text" class="rx-pad-field" data-field="pet" data-pet-id="${escAttr(data.petId)}" value="${escAttr(data.pet)}" placeholder="Pet name" autocomplete="off" readonly>
            </span>
          </label>
          <label class="rx-pad-date-field">Date: <input type="date" class="rx-pad-field" data-field="date" value="${escAttr(data.date)}"></label>
        </div>
        <div class="rx-pad-field-row">
          <label>Owner's Name: <input type="text" class="rx-pad-field" data-field="owner" value="${escAttr(data.owner)}" placeholder="Owner name" readonly></label>
        </div>
        <div class="rx-pad-field-row rx-pad-vacc-row${data.lastVaccinationText ? "" : " hidden"}" data-rx-vacc-wrap>
          <label class="rx-pad-vacc-label">Last vaccinated:
            <span class="rx-pad-vacc-text" data-field="lastVaccination">${escAttr(data.lastVaccinationText || "")}</span>
          </label>
        </div>
        <div class="rx-pad-meds-area">
          <div class="rx-pad-rx-symbol" aria-hidden="true">Rx</div>
          <div data-rx-meds>${medBlocks}</div>
        </div>
        <footer class="rx-pad-footer">
          <div class="rx-pad-footer-row">
            <div class="rx-pad-footer-col rx-pad-followup">
              <label>Follow up: <input type="text" class="rx-pad-field rx-pad-footer-field" data-field="followUp" value="${escAttr(data.followUp)}"></label>
            </div>
            <div class="rx-pad-footer-col rx-pad-signature">
              <div class="rx-pad-signature-line" aria-hidden="true"></div>
              <div class="rx-pad-signature-label">Veterinarian</div>
            </div>
          </div>
          <div class="rx-pad-page" aria-hidden="true">Page 1 of 1</div>
        </footer>
      </article>`;
  }

  function chromeToolbarHtml(data, opts) {
    const showPet = opts.showPetPicker !== false;
    return `
      <div class="rx-pad-toolbar" data-rx-toolbar>
        <div class="rx-pad-toolbar-fields">
          ${
            showPet
              ? `<label class="rx-pad-toolbar-label">Pet
                  <select data-rx-pet-select aria-label="Select pet">${petOptionsHtml(opts.pets, data.petId)}</select>
                </label>`
              : ""
          }
          <label class="rx-pad-toolbar-label">Status
            <select data-rx-status aria-label="Prescription status">
              <option value="DRAFT" ${data.rxStatus === "DRAFT" ? "selected" : ""}>Draft</option>
              <option value="SAVED" ${data.rxStatus === "SAVED" ? "selected" : ""}>Saved</option>
              <option value="DONE" ${data.rxStatus === "DONE" ? "selected" : ""}>Done</option>
            </select>
          </label>
        </div>
        <div class="rx-pad-toolbar-actions">
          <button type="button" data-rx-add-line>+ Add medicine</button>
          ${opts.includeModalActions ? `
            <button type="button" data-rx-save class="rx-pad-btn rx-pad-btn-save">Save</button>
            <button type="button" data-rx-print class="rx-pad-btn rx-pad-btn-print">Print PDF</button>
            <button type="button" data-rx-close class="rx-pad-btn rx-pad-btn-close">Close</button>` : ""}
        </div>
      </div>`;
  }

  function bindEditor(root, opts) {
    const data = normalizeData(opts.initialData);
    const medsEl = root.querySelector("[data-rx-meds]");
    const petSel = root.querySelector("[data-rx-pet-select]");
    const statusSel = root.querySelector("[data-rx-status]");
    const petInp = () => root.querySelector('[data-field="pet"]');
    const ownerInp = () => root.querySelector('[data-field="owner"]');
    const dateInp = () => root.querySelector('[data-field="date"]');

    function reindexMeds() {
      medsEl.querySelectorAll("[data-med-idx]").forEach((block, i) => {
        block.setAttribute("data-med-idx", String(i));
        const bullet = block.querySelector(".rx-pad-bullet");
        if (bullet) bullet.textContent = rxBullet(i);
      });
    }

    function removeMedLine(block) {
      if (!block) return;
      const blocks = medsEl.querySelectorAll("[data-med-idx]");
      if (blocks.length <= 1) {
        block.querySelector('[data-field="drug"]').value = "";
        block.querySelector('[data-field="qty"]').value = "";
        block.querySelector('[data-field="sig"]').value = "";
        return;
      }
      const focusTarget = block.nextElementSibling || block.previousElementSibling;
      block.remove();
      reindexMeds();
      focusTarget?.querySelector('[data-field="drug"]')?.focus();
    }

    function isLineEmpty(block) {
      const drug = block.querySelector('[data-field="drug"]')?.value?.trim() || "";
      const qty = block.querySelector('[data-field="qty"]')?.value?.trim() || "";
      const sig = block.querySelector('[data-field="sig"]')?.value?.trim() || "";
      return !drug && !qty && !sig;
    }

    function wireMedLineKeys(block) {
      if (block.dataset.rxKeysBound === "1") return;
      block.dataset.rxKeysBound = "1";

      const drug = block.querySelector('[data-field="drug"]');
      const qty = block.querySelector('[data-field="qty"]');
      const sig = block.querySelector('[data-field="sig"]');

      block.querySelector(".rx-pad-med-remove")?.addEventListener("click", () => removeMedLine(block));

      drug?.addEventListener("keydown", (e) => {
        if (e.key === "Enter") {
          e.preventDefault();
          (qty || sig)?.focus();
        } else if (e.key === "Backspace" && !drug.value && drug.selectionStart === 0 && isLineEmpty(block)) {
          e.preventDefault();
          removeMedLine(block);
        }
      });

      qty?.addEventListener("keydown", (e) => {
        if (e.key === "Enter") {
          e.preventDefault();
          sig?.focus();
        }
      });

      sig?.addEventListener("keydown", (e) => {
        if (e.key === "Enter") {
          e.preventDefault();
          addMedLine(true);
        } else if (e.key === "Backspace" && !sig.value && sig.selectionStart === 0 && isLineEmpty(block)) {
          e.preventDefault();
          removeMedLine(block);
        }
      });
    }

    function wireAllMedLines() {
      medsEl.querySelectorAll("[data-med-idx]").forEach((block) => wireMedLineKeys(block));
    }

    function addMedLine(focusDrug) {
      const idx = medsEl.querySelectorAll("[data-med-idx]").length;
      const wrap = document.createElement("div");
      wrap.innerHTML = medBlockHtml(idx, defaultLine());
      const block = wrap.firstElementChild;
      medsEl.appendChild(block);
      reindexMeds();
      wireMedLineKeys(block);
      if (focusDrug !== false) block.querySelector('[data-field="drug"]')?.focus();
      return block;
    }

    root.addEventListener("click", (e) => {
      if (e.target.closest("[data-rx-add-line]")) {
        e.preventDefault();
        addMedLine(true);
      }
    });

    wireAllMedLines();

    async function refreshLicenseDisplay(prescriber) {
      const name = (prescriber || data.prescriber || "").trim();
      let license = (data.prescriberLicenseNo || "").trim();
      if (!license && typeof g.resolveVetLicenseNo === "function") {
        license = await g.resolveVetLicenseNo(name);
      }
      data.prescriberLicenseNo = license || "";
    }

    async function fillFromPet(petId, petHint) {
      const id = Number(petId);
      if (!Number.isFinite(id) || id <= 0) return;

      let pet = petHint || (opts.pets || []).find((p) => Number(p.id) === id) || null;
      if (g.Api && typeof g.Api.pets?.get === "function") {
        try {
          pet = await g.Api.pets.get(id);
        } catch (_) {
          /* keep hint */
        }
      }
      if (!pet) return;

      data.petId = id;
      const pEl = petInp();
      if (pEl) {
        pEl.value = pet.name || "";
        pEl.dataset.petId = String(id);
      }

      let ownerName = pet.owner || "";
      if (typeof g.ownerForPet === "function") {
        try {
          ownerName = (await g.ownerForPet(id)) || ownerName;
        } catch (_) {
          /* keep */
        }
      }
      const oEl = ownerInp();
      if (oEl) oEl.value = ownerName || "";

      const dEl = dateInp();
      if (dEl && !dEl.value) dEl.value = todayIso();

      applyPetMeta(root, pet);
      if (typeof opts.onPetSelect === "function") opts.onPetSelect(pet);
    }

    async function syncPetFromSelect() {
      if (!petSel) return;
      const petId = Number(petSel.value);
      if (!Number.isFinite(petId) || petId <= 0) return;
      await fillFromPet(petId);
    }

    petSel?.addEventListener("change", () => {
      syncPetFromSelect();
    });
    refreshLicenseDisplay(data.prescriber);

    // Auto-fill when a pet is already selected
    if (petSel && petSel.value) {
      syncPetFromSelect();
    } else if (data.petId) {
      fillFromPet(data.petId);
    }

    function getData() {
      const lines = [];
      medsEl.querySelectorAll("[data-med-idx]").forEach((block) => {
        const drug = block.querySelector('[data-field="drug"]')?.value?.trim() || "";
        const qtyRaw = block.querySelector('[data-field="qty"]')?.value?.trim() || "";
        const sig = block.querySelector('[data-field="sig"]')?.value?.trim() || "";
        if (!drug && !sig) return;
        lines.push({
          drug,
          dosage: "",
          directions: sig,
          dispenseQty: qtyRaw ? parseInt(qtyRaw, 10) || qtyRaw : null,
        });
      });
      const pEl = petInp();
      const petIdFromPad = pEl?.dataset?.petId ? Number(pEl.dataset.petId) : 0;
      return {
        petId: petSel && petSel.value ? Number(petSel.value) : petIdFromPad || data.petId,
        pet: pEl?.value?.trim() || "",
        owner: ownerInp()?.value?.trim() || "",
        date: dateInp()?.value || data.date || todayIso(),
        prescriber: data.prescriber,
        prescriberLicenseNo: data.prescriberLicenseNo || "",
        followUp: root.querySelector('[data-field="followUp"]')?.value?.trim() || "",
        daysSupply: root.querySelector('[data-field="followUp"]')?.value?.trim() || "",
        rxStatus: statusSel?.value || data.rxStatus || "SAVED",
        lines: lines.length ? lines : [defaultLine()],
      };
    }

    return {
      getData,
      addMedLine,
      syncPetFromSelect,
      destroy() {},
    };
  }

  function defaultPrescriber() {
    return (
      (typeof g.getUserName === "function" ? g.getUserName() : "") ||
      g.localStorage?.getItem("userDisplayName") ||
      g.localStorage?.getItem("username") ||
      "Vet"
    );
  }

  function mount(mountEl, options) {
    if (!mountEl) return null;
    const opts = options || {};
    const data = normalizeData(opts.initialData);
    if (!data.prescriber) data.prescriber = defaultPrescriber();

    const showChrome = opts.showToolbar !== false;
    mountEl.innerHTML = `
      <div class="rx-pad-editor-wrap">
        ${showChrome ? chromeToolbarHtml(data, { ...opts, includeModalActions: false }) : ""}
        <div class="rx-pad-stage rx-pad-stage-inline">
          <div class="rx-pad-paper-frame">
            ${sheetHtml(data)}
          </div>
        </div>
      </div>`;
    const api = bindEditor(mountEl, { ...opts, initialData: data });
    if (typeof g.resolveVetLicenseNo === "function") {
      g.resolveVetLicenseNo(data.prescriber).then((lic) => {
        data.prescriberLicenseNo = lic || data.prescriberLicenseNo || "";
      }).catch(() => {});
    }
    if (typeof opts.onChange === "function") {
      mountEl.addEventListener("input", () => opts.onChange(api.getData()));
      mountEl.addEventListener("change", () => opts.onChange(api.getData()));
    }
    return api;
  }

  function openModal(modalRoot, options) {
    if (!modalRoot) return null;
    const opts = options || {};
    const data = normalizeData(opts.initialData);
    if (!data.prescriber) data.prescriber = defaultPrescriber();

    modalRoot.innerHTML = `
      <div class="rx-pad-modal-backdrop" data-rx-modal>
        <div class="rx-pad-modal-shell">
          <div class="rx-pad-editor-wrap">
            ${chromeToolbarHtml(data, { ...opts, includeModalActions: true, showPetPicker: opts.showPetPicker !== false })}
            <div class="rx-pad-stage">
              <div class="rx-pad-paper-frame">
                ${sheetHtml(data)}
              </div>
            </div>
          </div>
        </div>
      </div>`;
    const inner = modalRoot.querySelector("[data-rx-modal]");
    const api = bindEditor(inner, { ...opts, initialData: data });

    if (typeof g.resolveVetLicenseNo === "function") {
      g.resolveVetLicenseNo(data.prescriber).then((lic) => {
        data.prescriberLicenseNo = lic || data.prescriberLicenseNo || "";
      }).catch(() => {});
    }

    inner.querySelector("[data-rx-close]")?.addEventListener("click", () => {
      modalRoot.innerHTML = "";
      opts.onClose?.();
    });

    inner.querySelector("[data-rx-save]")?.addEventListener("click", async () => {
      const payload = api.getData();
      if (!payload.petId) {
        alert("Select a pet first.");
        return;
      }
      if (!payload.pet?.trim()) {
        alert("Pet name is required.");
        return;
      }
      if (!payload.owner?.trim()) {
        alert("Owner name is required. Select a pet with a linked owner.");
        return;
      }
      if (opts.onSave) await opts.onSave(payload);
    });

    inner.querySelector("[data-rx-print]")?.addEventListener("click", async () => {
      const payload = api.getData();
      if (!payload.petId) {
        alert("Select a pet first.");
        return;
      }
      if (!payload.pet?.trim()) {
        alert("Pet name is required.");
        return;
      }
      if (!payload.owner?.trim()) {
        alert("Owner name is required. Select a pet with a linked owner.");
        return;
      }
      if (opts.onPrint) await opts.onPrint(payload);
    });

    return api;
  }

  g.BayportRxPadEditor = { mount, openModal, normalizeData };
})(typeof globalThis !== "undefined" ? globalThis : typeof window !== "undefined" ? window : this);
