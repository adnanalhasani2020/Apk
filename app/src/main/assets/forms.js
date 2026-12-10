(function(mode, payload) {
  "use strict";
  if (location.protocol !== "https:" || location.hostname !== "judg.moj.gov.ye" || location.port !== "8065") return {error:"origin"};
  if (document.querySelector('input[type=password]') || /login|register|signin|usersTbs\/create/i.test(location.pathname)) return {error:"auth"};
  const allowed = new Set(["text","search","tel","email","url","number","date","datetime-local","time","month","week","checkbox","radio","textarea","select-one","select-multiple"]);
  const controls = Array.from(document.querySelectorAll("input,textarea,select"));
  const all = controls.filter(e =>
    allowed.has(e.type) && !/^(themeRadios|layoutRadios)$/.test(e.name) && !e.disabled && !e.readOnly && e.getClientRects().length &&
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
  const groups = ["Plaintiffs","Defendants","Attachments"];
  const rows = groups.map(group => new Set(fields.map(e => {
    const m = /^(Plaintiffs|Defendants|Attachments)\[(\d+)\]\./.exec(e.name);
    return m && m[1]===group ? m[2] : null;
  }).filter(x=>x!==null)).size);
  const read = e => e.type==="checkbox"||e.type==="radio" ? e.checked :
    e.multiple ? Array.from(e.selectedOptions,o=>o.value) : e.value;
  const matched = (f,el) => el && el.isConnected &&
    JSON.stringify(richMap.has(f.key)?el.innerText:read(el))===JSON.stringify(f.value);
  if (mode === "schema") return {fields:fields.map(e=>({id:e.id,name:e.name,type:e.type,required:e.required})), richEditors:rich.map(e=>({key:editorKey(e),type:"plain-text-editor"})), skipped: all.length-fields.length, unsupported:{fileInputs:document.querySelectorAll('input[type=file]').length, editors:editors.length-rich.length, frames:document.querySelectorAll('iframe').length}};
  if (mode === "capture" || mode === "offline") return {page,rows,fields:fields.map(e=>({
    key:identity(e),value:read(e),meta:mode==="offline"?{label:String(e.labels?.[0]?.textContent||e.placeholder||e.name||e.id).trim().slice(0,100),options:e.type==="select-one"?Array.from(e.options).filter(o=>!o.disabled||o.value===e.value).map(o=>[o.value,o.text]):undefined}:undefined
  })).concat(rich.map(e=>({key:editorKey(e),value:e.innerText,meta:mode==="offline"?{label:JSON.parse(editorKey(e))[1]}:undefined})))};
  if (["restore","parents","verify"].includes(mode)) {
    if(payload && payload.starter && payload.page==="local"){
      if(!fields.some(e=>e.name==="Plaintiffs[0].LitName")||!fields.some(e=>e.name==="Defendants[0].LitName"))return {error:"page"};
      if(!Array.isArray(payload.fields))return {error:"schema_changed"};
      const subset=payload.fields.filter(f=>f.value!=="").map(f=>({...f}));
      for(const f of subset){
        const [kind,name,type]=JSON.parse(f.key);
        if(kind==="rich-text"&&["lawsDetlsEditor","lawsResEditor","plaReqEditor"].includes(name))continue;
        if(!/^(Plaintiffs|Defendants)\[\d+\]\.Lit(Name|Phone|Adres|Email)$|^(Plaintiffs|Defendants)\[\d+\]\.JobDet$/.test(name))return {error:"schema_changed"};
        const found=fields.filter(e=>e.name===name && ["text","tel","email","textarea"].includes(e.type));
        if(found.length!==1)return {error:"schema_changed"};
        f.key=identity(found[0]);
      }
      payload={page,fields:subset,rows:payload.rows.slice(0,2)};
    }
    if (!payload || payload.page !== page) return {error:"page"};
    const map = new Map(fields.map(e=>[identity(e),e]));
    // Dependent selects may be disabled while their parent is loading.
    if(mode==="parents")for(const e of controls){
      if(e.disabled && e.tagName==="SELECT" && ["Lawsuit.Side1No","Lawsuit.Side2No"].includes(e.name)
        && !map.has(identity(e)))map.set(identity(e),e);
    }
    if (Array.isArray(payload.rows) && payload.rows.some((n,i)=>n!==rows[i])) return {error:"rows",rows};
    if (!Array.isArray(payload.fields) || payload.fields.some(f=>!f || (!map.has(f.key) && !richMap.has(f.key)))) return {error:"schema_changed"};
    if(mode==="verify"){
      const restored=payload.fields.filter(f=>matched(f,map.get(f.key)||richMap.get(f.key))).length;
      return {restored,skipped:payload.fields.length-restored};
    }
    let restored=0, skipped=0;
    const rank=f=>{
      const e=map.get(f.key);
      if(!e || e.tagName!=="SELECT")return 4;
      const pos=["Lawsuit.LawsTypeNo","Lawsuit.Side1No","Lawsuit.Side2No"].indexOf(e.name);
      return pos<0 ? 3 : pos;
    };
    for (const f of payload.fields.slice().sort((a,b)=>rank(a)-rank(b))) {
      if(mode==="parents" && rank(f)>2)continue;
      if(mode==="parents" && map.get(f.key).disabled)return {pending:true};
      if(matched(f,map.get(f.key)||richMap.get(f.key))){restored++;continue;}
      if(mode==="parents" && skipped)break;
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
      if(mode==="parents")return {pending:true};
      const actual=e.type==="checkbox"||e.type==="radio"?e.checked:e.multiple?Array.from(e.selectedOptions,o=>o.value):e.value;
      if(JSON.stringify(actual)===JSON.stringify(f.value)) restored++; else skipped++;
    }
    return {restored,skipped,pending:skipped>0};
  }
  return {error:"mode"};
})
