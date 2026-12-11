// Bind draft values to the ministry's archived DOM. Keep its styles and layout.
(function (doc, locked, session) {
  document.documentElement.style.overflowY="auto";
  document.body.style.overflowY="auto";
  document.body.classList.remove("modal-open");
  document.querySelectorAll(".modal-backdrop,.blockUI,.loading-overlay,.preloader").forEach(e=>e.remove());
  const call = (operation, payload) => ArchiveDraft.record(session, JSON.stringify([operation, payload]));
  for (const [side, group] of ["Plaintiffs", "Defendants"].entries()) {
    const first = document.getElementsByName(group + "[0].LitName")[0];
    const row = first && first.closest("tr");
    if (!row) continue;
    for (let i = 1; i < doc.rows[side]; i++) {
      if (document.getElementsByName(group + "[" + i + "].LitName").length) continue;
      const copy = row.cloneNode(true);
      for (const el of [copy, ...copy.querySelectorAll("*")]) {
        for (const attr of ["name","id","for"]) {
          if (el.hasAttribute(attr)) el.setAttribute(attr, el.getAttribute(attr)
            .replace(group + "[0]",group + "[" + i + "]").replace(group + "_0__",group + "_" + i + "__"));
        }
      }
      row.parentNode.appendChild(copy);
    }
  }
  const bound = new Map();
  for (const field of doc.fields) {
    const [id,name,type,radio] = JSON.parse(field.key);
    let el;
    if (id === "rich-text") {
      el = [...document.querySelectorAll("[contenteditable],.note-editable")].find(e =>
        e.id === name || e.closest(".note-editor")?.previousElementSibling?.id === name);
    } else {
      el = (id && document.getElementById(id)) || [...document.getElementsByName(name)].find(e =>
        e.type === type && (type !== "radio" || e.value === radio));
    }
    if (!el) continue;
    bound.set(el,field);
    if (id === "rich-text") {el.contentEditable = String(!locked); el.textContent = field.value;}
    else {
      el.disabled = locked;
      if(!locked && el.type!=="file")el.readOnly=false;
      if (type === "radio" || type === "checkbox") el.checked = field.value === true;
      else if (type === "select-multiple") {
        for (const o of el.options) o.selected = (field.value || []).includes(o.value);
      } else {
        if (type === "select-one" && Array.isArray(field.archiveOptions)) {
          el.replaceChildren(...field.archiveOptions.map(([value,label]) => new Option(label,value)));
          if (!el.options.length) el.add(new Option("خيارات غير محفوظة",""));
        }
        el.value = field.value;
      }
    }
  }
  const changed = e => {
    const el = e.target, f = bound.get(el);
    if (!f || locked) return;
    let value = el.isContentEditable ? el.innerText : el.value;
    if (el.type === "radio" || el.type === "checkbox") value = el.checked;
    if (el.type === "select-multiple") value = [...el.selectedOptions].map(o=>o.value);
    call("change",[f.key,value]);
    if (el.type === "radio") for (const [other,field] of bound)
      if (other !== el && other.type === "radio" && other.name === el.name) call("change",[field.key,other.checked]);
  };
  document.oninput = changed;
  document.onchange = changed;
  document.onsubmit = e => e.preventDefault();
  document.onclick = e => {
    const b = e.target.closest("button,a,input[type=submit],input[type=button]");
    if (!b) return;
    e.preventDefault();
    const text = [b.textContent,b.value,b.id,b.getAttribute("data-da-action")].join(" ").replace(/[إأآ]/g,"ا");
    if (!locked && /addDefendant|اضافة\s*مدع[ىي]?\s*عليه/i.test(text)) call("append",1);
    else if (!locked && /addPlaintiff|اضافة\s*مدع/i.test(text)) call("append",0);
  };
  return [...bound.keys()].some(e => e.name === "Plaintiffs[0].LitName");
})
