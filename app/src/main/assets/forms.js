(function(mode, payload) {
  "use strict";
  if (location.protocol !== "https:" || location.hostname !== "judg.moj.gov.ye" || location.port !== "8065") return {error:"origin"};
  if (document.querySelector('input[type=password]') || /login|register|signin|usersTbs\/create/i.test(location.pathname)) return {error:"auth"};
  const allowed = new Set(["text","search","tel","email","url","number","date","datetime-local","time","month","week","checkbox","radio","textarea","select-one","select-multiple"]);
  const all = Array.from(document.querySelectorAll("input,textarea,select")).filter(e =>
    allowed.has(e.type) && !e.disabled && !e.readOnly && e.getClientRects().length &&
    !/password|passwd|token|csrf|otp|captcha|secret|verification|username|login|رمز.التحقق/i.test([e.id,e.name,e.autocomplete,e.placeholder].join(" ")) &&
    (e.id || e.name));
  const identity = e => JSON.stringify([e.id || "",e.name || "",e.type,e.type === "radio" ? e.value : ""]);
  const count = new Map();
  for (const e of all) count.set(identity(e),(count.get(identity(e)) || 0)+1);
  const fields = all.filter(e => count.get(identity(e)) === 1);
  // Support Summernote-like rich text editors without persisting executable HTML.
  // Only uniquely identifiable editors are eligible for automatic restoration.
  const editors = Array.from(document.querySelectorAll('[contenteditable=true]')).filter(e =>
    e.getClientRects().length && !e.closest('[contenteditable=false]') &&
    !/password|token|otp|captcha|secret|login/i.test([e.id,e.getAttribute("aria-label")].join(" ")));
  const editorKey = e => {
    const wrapper = e.closest(".note-editor");
    const previous = wrapper && wrapper.previousElementSibling;
    const id = e.id || (previous && (previous.id || previous.name));
    return id ? JSON.stringify(["rich-text",id]) : null;
  };
  const rich = editors.filter(e => editorKey(e) && editors.filter(x=>editorKey(x)===editorKey(e)).length===1);
  const richMap = new Map(rich.map(e=>[editorKey(e),e]));
  const page = location.pathname + location.search;
  if (mode === "schema") return {fields:fields.map(e=>({id:e.id,name:e.name,type:e.type,required:e.required})), richEditors:rich.map(e=>({key:editorKey(e),type:"plain-text-editor"})), skipped: all.length-fields.length, unsupported:{fileInputs:document.querySelectorAll('input[type=file]').length, editors:editors.length-rich.length, frames:document.querySelectorAll('iframe').length}};
  if (mode === "capture") return {page,fields:fields.map(e=>({
    key:identity(e),value:e.type==="checkbox"||e.type==="radio" ? e.checked : e.multiple ? Array.from(e.selectedOptions,o=>o.value) : e.value
  })).concat(rich.map(e=>({key:editorKey(e),value:e.innerText})))};
  if (mode === "restore") {
    if (!payload || payload.page !== page) return {error:"page"};
    const map = new Map(fields.map(e=>[identity(e),e]));
    if (!Array.isArray(payload.fields) || payload.fields.some(f=>!f || (!map.has(f.key) && !richMap.has(f.key)))) return {error:"schema_changed"};
    let restored=0, skipped=0;
    for (const f of payload.fields) {
      if (richMap.has(f.key)) {
        const editor=richMap.get(f.key);
        if (!editor.isConnected || typeof f.value!=="string") {skipped++;continue;}
        editor.innerText=f.value;
        editor.dispatchEvent(new Event("input",{bubbles:true}));
        editor.dispatchEvent(new Event("change",{bubbles:true}));
        if(editor.innerText===f.value) restored++; else skipped++;
        continue;
      }
      const e=map.get(f.key);
      if (!e || !e.isConnected) {skipped++;continue;}
      if (e.type==="checkbox"||e.type==="radio") {
        Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,"checked").set.call(e,!!f.value);
      } else if (e.multiple) {
        if (!Array.isArray(f.value) || f.value.some(v=>!Array.from(e.options).some(o=>o.value===v))) {skipped++;continue;}
        for (const o of e.options) o.selected=f.value.includes(o.value);
      } else {
        if (e.tagName==="SELECT" && !Array.from(e.options).some(o=>o.value===f.value)) {skipped++;continue;}
        const proto=e.tagName==="TEXTAREA"?HTMLTextAreaElement.prototype:e.tagName==="SELECT"?HTMLSelectElement.prototype:HTMLInputElement.prototype;
        Object.getOwnPropertyDescriptor(proto,"value").set.call(e,f.value);
      }
      e.dispatchEvent(new Event("input",{bubbles:true}));
      e.dispatchEvent(new Event("change",{bubbles:true}));
      const actual=e.type==="checkbox"||e.type==="radio"?e.checked:e.multiple?Array.from(e.selectedOptions,o=>o.value):e.value;
      if(JSON.stringify(actual)===JSON.stringify(f.value)) restored++; else skipped++;
    }
    return {restored,skipped};
  }
  return {error:"mode"};
})
