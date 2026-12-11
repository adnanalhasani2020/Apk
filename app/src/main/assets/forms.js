(function(mode, payload) {
  "use strict";
  if (location.protocol !== "https:" || location.hostname !== "judg.moj.gov.ye" || location.port !== "8065") return {error:"origin"};
  if (document.querySelector('input[type=password]') || /login|register|signin|usersTbs\/create/i.test(location.pathname)) return {error:"auth"};
  const allowed = new Set(["text","search","tel","email","url","number","date","datetime-local","time","month","week","checkbox","radio","textarea","select-one","select-multiple"]);
  const controls = Array.from(document.querySelectorAll("input,textarea,select"));
  const all = controls.filter(e =>
    allowed.has(e.type) && !/^(themeRadios|layoutRadios)$/.test(e.name) && !e.disabled && (!e.readOnly||e.type==="date"||/^(yyyy[-/]mm[-/]dd|dd[-/]mm[-/]yyyy)$/i.test(e.placeholder||"")) && e.getClientRects().length &&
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

  const lawsuit=rows[0]>0&&rows[1]>0;
  const rules=e=>{
    const attr=k=>e.getAttribute?.(k)||"";
    const limit=(...keys)=>{for(const k of keys){let v=attr(k);if(/^\d+$/.test(v))return Number(v);}return -1};
    const max=limit("maxlength","data-val-length-max","data-val-maxlength-max");
    return {linked:!!attr("onchange")||!!attr("data-cascade-from")||/^Lawsuit\./.test(e.name),max:max>=0?max:/^(Plaintiffs|Defendants)\[\d+\]\.(LitName|JobDet)$/.test(e.name)?70:-1,
      min:limit("minlength","data-val-length-min","data-val-minlength-min"),
      required:!!(e.required||attr("data-val-required")||attr("aria-required")==="true"),
      pattern:e.pattern||attr("data-val-regex-pattern"),low:e.min||attr("data-val-range-min"),high:e.max||attr("data-val-range-max"),
      hint:e.placeholder||"",email:e.type==="email"||!!attr("data-val-email"),
      date:e.type==="date"||/^(yyyy[-/]mm[-/]dd|dd[-/]mm[-/]yyyy)$/i.test(e.placeholder||"")};
  };
  if(mode==="route"&&!lawsuit){
    const normalize=s=>(s||"").replace(/[إأآ]/g,"ا").replace(/ى/g,"ي").replace(/[^\u0621-\u063a\u0641-\u064a]/g,"");
    const links=Array.from(document.querySelectorAll("a[href]"));
    for(const [step,labels] of [[2,["إنشاء دعوى","إنشاء دعوى جديدة","إضافة دعوى"]],[1,["الدعاوى"]]]){
      if(step<=payload.step)continue;
      const urls=new Set();
      for(const link of links){
        if(!labels.some(l=>normalize(l)===normalize(link.textContent))||link.hasAttribute("download")||link.hasAttribute("data-method"))continue;
        try{
          const raw=link.getAttribute("href").trim();
          if(!raw||raw.startsWith("#"))continue;
          const url=new URL(raw,location.href);
          if(url.origin===location.origin&&!url.username&&!url.password&&url.pathname!==location.pathname&&
             !/delete|remove|logout|submit|cancel|edit/i.test(url.pathname)&&!url.search)urls.add(url.href);
        }catch(_){}
      }
      if(urls.size===1)return {target:[...urls][0],step};
    }
    return {};
  }
  if(mode==="expand"&&lawsuit){
    if(!payload.starter&&payload.page!==page)return {error:"page"};
    for(const i of [0,1]){
      if(rows[i]>=payload.rows[i])continue;
      const group=groups[i],form=fields.find(e=>e.name===group+"[0].LitName")?.form;
      if(!form)return {error:"rows"};
      const buttons=Array.from(form.querySelectorAll('button[type=button],input[type=button],a[href="#"],a:not([href])')).filter(b=>{
        if(b.disabled||!b.getClientRects().length||b.getAttribute("aria-disabled")==="true")return false;
        const label=(b.textContent||b.value||b.title||b.getAttribute("aria-label")||"").replace(/[إأآ]/g,"ا").replace(/[ىي]/g,"ي").replace(/[^\u0621-\u063a\u0641-\u064a]/g,"");
        const ident=[b.id,b.name,b.getAttribute("onclick")].join(" ");
        return (i===0?/^اضافةمدع(ي)?(اخر|جديد)?$/:/^اضافةمدعيعليه(اخر|جديد)?$/).test(label)||
          (i===0?/\baddPlaintiff(?:Row|Button|Btn)?\b/i:/\baddDefendant(?:Row|Button|Btn)?\b/i).test(ident);
      });
      if(buttons.length!==1)return {error:"rows"};
      if(window.daPending===group+rows[i])return {pending:true};
      window.daPending=group+rows[i];buttons[0].click();return {added:true};
    }
    window.daPending=null;return {complete:true};
  }
  if(mode==="archiveHtml"){
    if(!lawsuit || !document.getElementById("da-mobile"))return {error:"page"};
    const clone=document.documentElement.cloneNode(true);
    const originals=[...document.querySelectorAll("link[rel=stylesheet]")];
    const links=[...clone.querySelectorAll("link[rel=stylesheet]")];
    links.forEach((link,i)=>{
      try{
        const sheet=originals[i].sheet;
        if(!sheet)throw Error("sheet");
        const style=document.createElement("style");
        style.textContent=[...sheet.cssRules].map(r=>r.cssText).join("\n");
        if(link.media)style.media=link.media;
        link.replaceWith(style);
      }catch(_){link.remove();}
    });
    const liveImages=[...document.images];
    [...clone.querySelectorAll("img")].forEach((img,i)=>{
      try{
        const live=liveImages[i],c=document.createElement("canvas");
        if(!live.complete||!live.naturalWidth||live.naturalWidth*live.naturalHeight>2000000)throw Error("image");
        c.width=live.naturalWidth;c.height=live.naturalHeight;
        c.getContext("2d").drawImage(live,0,0);
        img.src=c.toDataURL("image/png");
      }catch(_){img.removeAttribute("src");}
      img.removeAttribute("srcset");
    });
    clone.querySelectorAll("script,iframe,frame,object,embed,base,link,meta[http-equiv],input[type=hidden],input[type=password],.modal-backdrop,.blockUI,.loading-overlay,.preloader,.select2-container,.dropdown-menu.show").forEach(e=>e.remove());
    clone.querySelectorAll("[contenteditable],.note-editable").forEach(e=>{e.textContent="";});
    for(const e of clone.querySelectorAll("*")){
      for(const a of [...e.attributes]){
        if(a.name==="onclick")e.setAttribute("data-da-action",a.value.match(/addPlaintiff|addDefendant/i)?.[0]||"");
        if(/^on/i.test(a.name)||/^(srcdoc|ping|action|formaction|autofocus|nonce|integrity|data-token|data-csrf)$/i.test(a.name)||(/^(href|src|xlink:href)$/i.test(a.name)&&!/^(#|data:image\/(png|jpeg|gif|webp);base64,)/i.test(a.value)))e.removeAttribute(a.name);
      }
      if(e.matches("input")&&!["radio","checkbox","button","submit","reset"].includes(e.type))e.removeAttribute("value");
      if(e.matches("input[type=radio],input[type=checkbox]"))e.removeAttribute("checked");
      if(e.matches("textarea"))e.textContent="";
      if(e.matches("option"))e.removeAttribute("selected");
      if(e.matches("select")){e.classList.remove("select2-hidden-accessible");e.removeAttribute("aria-hidden");e.removeAttribute("tabindex");}
    }
    clone.querySelectorAll(".modal.show").forEach(e=>{e.classList.remove("show");e.style.display="none";});
    const body=clone.querySelector("body"),head=clone.querySelector("head");
    if(!body||!head)return {error:"body"};
    body.classList.remove("modal-open");body.style.removeProperty("overflow");body.style.removeProperty("padding-right");
    const policy=document.createElement("meta");
    policy.httpEquiv="Content-Security-Policy";
    policy.content="default-src 'none'; style-src 'unsafe-inline'; img-src data:; font-src data:; form-action 'none'; base-uri 'none'";
    head.prepend(policy);
    const extra=document.createElement("style");
    extra.textContent="html,body{max-width:100%!important;overflow-x:hidden!important;overflow-y:auto!important}body{position:static!important;height:auto!important}select.select2-hidden-accessible,select{max-width:100%!important}select:not([hidden]){clip:auto!important;clip-path:none!important;position:static!important}";
    head.appendChild(extra);
    return {html:"<!doctype html>"+clone.outerHTML};
  }
  if(mode==="identify")return {lawsuit,path:location.pathname};
  if(mode==="layout"){
    if(!lawsuit)return {lawsuit:false};
    if(!document.getElementById("da-mobile")){
      let view=document.querySelector('meta[name=viewport]');
      if(!view){view=document.createElement("meta");view.name="viewport";document.head.appendChild(view);}
      view.content="width=device-width, initial-scale=1";
      const style=document.createElement("style");style.id="da-mobile";
      style.textContent='@media(max-width:1100px){.da-wrap{min-width:0!important;max-width:100%!important;box-sizing:border-box!important;overflow-wrap:normal;word-break:normal;white-space:normal!important}.da-panel,.da-panel>tbody,.da-panel>thead,.da-panel>tfoot,.da-line,.da-line>td,.da-line>th,.da-stack{display:block!important;width:100%!important;max-width:100%!important;min-width:0!important;box-sizing:border-box!important;white-space:normal!important;height:auto!important;float:none!important;margin-inline:0!important}.da-panel{direction:rtl}.da-line{padding-block:6px;border-bottom:1px solid #dae5ea}.da-line>td,.da-line>th{padding:4px 6px!important;text-align:start!important}.da-wrap :is(input:not([type=checkbox]):not([type=radio]):not([type=hidden]):not([type=submit]):not([type=button]),textarea,select,.select2-container,.note-editor){width:100%!important;min-width:0!important;max-width:100%!important;box-sizing:border-box!important;font-size:16px!important}.da-wrap .input-group{flex-wrap:wrap!important}.da-wrap .input-group>input{flex:1 1 50%!important}.da-meter{display:block;direction:rtl;font-size:13px;color:#006c63;padding:4px 0;white-space:normal}}';
      style.textContent+=`
        @media(max-width:1100px){
          table.da-panel>colgroup,table.da-panel>thead:not(:has(input:not([type=hidden]),select,textarea,[contenteditable=true])),.da-panel .da-heading,.da-panel .da-heading>th,.da-panel .da-heading>td,
          .da-panel .da-redundant:empty,.da-wrap .da-repeat{display:none!important}
          .da-panel>thead,.da-panel>tbody,.da-panel>tfoot,.da-panel .da-line,.da-panel .da-line>td,.da-panel .da-line>th{
            table-layout:auto!important;position:static!important;white-space:normal!important;
            overflow-wrap:normal!important;word-break:normal!important;writing-mode:horizontal-tb!important;
            min-height:0!important;max-height:none!important;line-height:1.55!important
          }
          .da-panel>thead{border:none!important;padding:0!important}\n          .da-panel .da-heading{display:none!important;height:0!important;min-height:0!important}\n          .da-panel .da-line>td,.da-panel .da-line>th{overflow-wrap:normal!important;word-break:normal!important;writing-mode:horizontal-tb!important}
          .da-panel .da-line>td,.da-panel .da-line>th{padding:7px 5px!important;border:0!important}
          .da-panel .da-line{border:1px solid #d9e5e8!important;border-radius:12px;padding:8px!important;margin-block:0 12px!important}
          .da-panel .da-line>td[data-da-title]::before{
            content:attr(data-da-title)!important;display:block!important;position:static!important;float:none!important;
            width:100%!important;max-width:100%!important;padding:0 0 5px!important;white-space:normal!important;
            text-align:right!important;font-size:15px;font-weight:600;color:#25445c;line-height:1.6!important
          }
          .da-panel .da-line>td.da-existing::before{content:none!important}
          .da-panel .da-line>td .da-wrap:not(.input-group){max-width:100%!important;min-width:0!important}
          .da-panel input[type=file]{width:100%!important;max-width:100%!important}
          .da-panel .da-line label{white-space:normal!important;word-break:normal!important;max-width:100%!important}
          .da-meter{line-height:1.6;text-align:start}
        }`;
      style.textContent+=`
        @media(max-width:1100px){
          html,body{max-width:100%!important;min-width:0!important}
          .da-wrap{min-width:0!important;max-width:100%!important;box-sizing:border-box!important}
          .da-wrap.table-responsive,.da-wrap.table-responsive-sm,.da-wrap.table-responsive-md{width:100%!important;overflow:visible!important}
          table.da-panel{display:block!important;width:100%!important;min-width:0!important;max-width:100%!important;table-layout:auto!important}
          table.da-panel>tbody,table.da-panel>tfoot,.da-panel tr.da-line,.da-panel tr.da-line>td,.da-panel tr.da-line>th{width:100%!important;min-width:0!important;max-width:100%!important;box-sizing:border-box!important}
          .da-panel .da-line>td>*,.da-panel .da-line>th>*{max-width:100%!important;min-width:0!important;box-sizing:border-box!important}
          .da-panel .da-line .input-group{display:flex!important;flex-wrap:wrap!important;width:100%!important;max-width:100%!important}
          .da-panel .da-line .input-group>*{min-width:0!important;max-width:100%!important}
          .da-panel .da-line .input-group>input{flex:1 1 100%!important;width:100%!important}
          .da-panel .da-line>td[data-da-title]::before{display:block!important;content:attr(data-da-title)!important}
          .da-panel .da-line>td.da-existing::before{content:none!important}
          .da-panel .da-line label,.da-panel .da-line small,.da-panel .da-line span{overflow-wrap:anywhere!important;white-space:normal!important}
        }
`;
      document.head.appendChild(style);
      const interactive='input:not([type=hidden]),select,textarea,button,a[href],[role=button],[onclick],[contenteditable=true]';
      const clean=s=>(s||"").replace(/\s+/g," ").trim();
      function stack(table){
        const list=Array.from(table.rows);
        let titles=[];
        for(const row of list){
          const cells=Array.from(row.cells);
          if(row.parentElement.tagName==="THEAD"&&row.querySelector(interactive))row.classList.add("da-line");
          const heading=cells.length>0&&!row.querySelector("input:not([type=hidden]),select,textarea,[contenteditable=true]")&&(row.parentElement.tagName==="THEAD"||cells.every(c=>c.tagName==="TH")||(!row.querySelector(interactive)&&cells.length>1&&(
            row.parentElement.tagName==="THEAD"||cells.every(c=>c.tagName==="TH")||
            (row===list[0]&&cells.length>=3&&/المدع|الجنسية|الهاتف|المستند|المرفق|التاريخ/.test(row.textContent)))));
          row.classList.toggle("da-heading",heading);
          if(heading){titles=cells.map(c=>clean(c.textContent));row.classList.remove("da-line");continue;}
          if(!row.getClientRects().length||row.hidden||getComputedStyle(row).display==="none")continue;
          row.classList.add("da-line");
          cells.forEach((cell,i)=>{
            cell.classList.toggle("da-redundant",!cell.querySelector(interactive)&&!clean(cell.textContent)&&!cell.querySelector("img,svg,canvas"));
            const control=cell.querySelector('input:not([type=hidden]),textarea,select');
            if(!control||control.closest("table")!==table||cell.tagName!=="TD")return;
            const title=clean(titles[i]||cell.getAttribute("data-label")||cell.getAttribute("data-title"));
            if(!title)return;
            const labeled=Array.from(cell.querySelectorAll("label")).some(l=>clean(l.textContent));
            cell.classList.toggle("da-existing",labeled);
            if(labeled)cell.removeAttribute("data-da-title");else cell.setAttribute("data-da-title",title);
            if(!control.labels?.length&&!control.hasAttribute("aria-label"))control.setAttribute("aria-label",title);
          });
        }
      }
      function dedupe(e){
        const cell=e.closest("td")||e.closest(".form-group")||e.parentElement;
        if(!cell)return;
        const native=Array.from(cell.querySelectorAll('small,span,div,p,label')).filter(n=>
          !n.classList.contains("da-meter")&&!n.querySelector(interactive)&&
          /^[0-9٠-٩۰-۹]+\s*(?:حرف|أحرف|حروف)\s*متبقي[ةه]?[.!]?$/.test(clean(n.textContent)));
        const limited=rules(e).max>=0;
        for(const n of native)n.classList.toggle("da-repeat",limited);
        e.daMeter.classList.toggle("da-repeat",!limited&&native.length>0);
      }
      const fit=()=>{
        for(const e of document.querySelectorAll('input[name^="Plaintiffs["],input[name^="Defendants["],input[name^="Attachments["],select[name^="Plaintiffs["],select[name^="Defendants["],select[name^="Attachments["],form input:not([type=hidden]),form textarea,form select,form [contenteditable=true]')){
          if(!e.getClientRects().length||e.closest('[hidden],.modal,.dropdown-menu')||e.type==="hidden")continue;
          for(let p=e.parentElement;p&&p!==document.body;p=p.parentElement){
            p.classList.add("da-wrap");
            if(p.tagName==="TABLE")p.classList.add("da-panel");
            if(p.tagName==="TR")p.classList.add("da-line");
            if(p.matches(".row,.form-group,.d-flex")&&!p.matches(".input-group,.note-toolbar"))p.classList.add("da-stack");
          }
          if(e.daMeter?.isConnected){dedupe(e);continue;}
          if(!["text","tel","email","textarea","search"].includes(e.type))continue;
          if(e.dataset.daReady)e.nextElementSibling?.matches(".da-meter")&&e.nextElementSibling.remove();e.dataset.daReady="1";
          const meter=document.createElement("small");meter.className="da-meter";e.daMeter=meter;
          (e.closest(".input-group")||e).after(meter);
          const update=()=>{
            const r=rules(e),n=e.value.length;
            const msg="المكتوب "+n+(r.max>=0?" • المتبقي "+(r.max-n):"")+(r.min>n?" • ينقص "+(r.min-n):"")+(r.required&&!n?" • مطلوب":"");
            if(meter.textContent!==msg)meter.textContent=msg;
            dedupe(e);
          };
          e.addEventListener("input",update);e.addEventListener("change",update);update();
        }
        document.querySelectorAll("table.da-panel").forEach(stack);
      };
      fit();
      new MutationObserver(ms=>{if(ms.some(m=>Array.from(m.addedNodes).some(n=>n.nodeType===1)))fit()}).observe(document.body,{childList:true,subtree:true});
    }
    return {lawsuit:true,path:location.pathname};
  }
  const stateKey="da-submit-v7";
  const alerts=()=>Array.from(document.querySelectorAll('.alert-success,.alert-danger,.toast-message,.swal2-title,.swal2-html-container,.validation-summary-errors,[role=alert]')).filter(e=>e.getClientRects().length);
  if(mode==="arm"&&lawsuit){
    const form=fields.find(e=>e.name==="Plaintiffs[0].LitName")?.form;
    if(!form)return {error:"form"};
    sessionStorage.removeItem(stateKey);
    if(window.daListener)form.removeEventListener("submit",window.daListener,true);
    window.daListener=()=>{
      window.daPrior=new Map(alerts().map(e=>[e,e.textContent]));
      sessionStorage.setItem(stateKey,JSON.stringify({nonce:payload.nonce,at:Date.now()}));
    };
    form.addEventListener("submit",window.daListener,true);
    return {armed:true};
  }
  if(mode==="result"){
    const a=JSON.parse(sessionStorage.getItem(stateKey)||"null");
    if(!a||a.nonce!==payload.nonce||Date.now()-a.at>120000)return {};
    const messages=alerts().filter(e=>window.daPrior?.get(e)!==e.textContent).map(e=>e.textContent.trim().replace(/\s+/g," "));
    const failed=messages.some(t=>/^(?:فشل|تعذر|لم يتم|حدث خطأ أثناء) (?:في )?(?:حفظ|تسجيل|إضافة|إنشاء) (?:بيانات )?الدعوى/.test(t));
    const saved=messages.some(t=>/^تم (?:حفظ|إضافة|تسجيل|إنشاء) (?:بيانات )?الدعوى(?: الجديدة)? بنجاح(?:[.!، ]|$)/.test(t));
    return {state:failed&&!saved?"failed":saved&&!failed?"saved":"unknown"};
  }
  const read = e => e.type==="checkbox"||e.type==="radio" ? e.checked :
    e.multiple ? Array.from(e.selectedOptions,o=>o.value) : e.value;
  const matched = (f,el) => el && el.isConnected &&
    JSON.stringify(richMap.has(f.key)?el.innerText:read(el))===JSON.stringify(f.value);
  if (mode === "schema") return {fields:fields.map(e=>({id:e.id,name:e.name,type:e.type,required:e.required})), richEditors:rich.map(e=>({key:editorKey(e),type:"plain-text-editor"})), skipped: all.length-fields.length, unsupported:{fileInputs:document.querySelectorAll('input[type=file]').length, editors:editors.length-rich.length, frames:document.querySelectorAll('iframe').length}};
  const cascadeNames=["Lawsuit.LawsTypeNo","Lawsuit.Side1No","Lawsuit.Side2No"];
  const cascadeContext=e=>{
    const i=cascadeNames.indexOf(e.name);
    if(i<1)return null;
    const parents=cascadeNames.slice(0,i).map(name=>controls.find(x=>x.name===name)?.value||"");
    return JSON.stringify(parents);
  };
  if (mode === "capture" || mode === "offline") return {page,rows,fields:fields.map(e=>({
    key:identity(e),value:read(e),meta:mode==="offline"?{...rules(e),label:String(e.labels?.[0]?.textContent||e.placeholder||e.name||e.id).trim().slice(0,100),context:cascadeContext(e),options:e.type.startsWith("select-")?Array.from(e.options).filter(o=>!o.disabled||o.selected||o.value===e.value).map(o=>[o.value,o.text]):undefined}:undefined
  })).concat(rich.map(e=>({key:editorKey(e),value:e.innerText,meta:mode==="offline"?{...rules(e),label:JSON.parse(editorKey(e))[1]}:undefined})))};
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
    for(const f of payload?.fields||[]){
      let k;try{k=JSON.parse(f.key)}catch(_){return {error:"schema_changed"}}
      if(!/^(Plaintiffs|Defendants)\[\d+\]\./.test(k[1]))continue;
      const match=fields.filter(e=>e.name===k[1]&&e.type===k[2]&&(k[2]!=="radio"||e.value===k[3]));
      if(match.length===1)f.key=identity(match[0]);
    }
    const map = new Map(fields.map(e=>[identity(e),e]));
    // Dependent selects may be disabled while their parent is loading.
    if(mode==="parents")for(const e of controls){
      if(e.disabled && e.tagName==="SELECT" && !/password|token|otp|captcha|secret|login/i.test(e.name)
        && !map.has(identity(e)))map.set(identity(e),e);
    }
    if (Array.isArray(payload.rows) && payload.rows.some((n,i)=>n!==rows[i])) return {error:"rows",rows};
    if (!Array.isArray(payload.fields) || payload.fields.some(f=>!f || (!map.has(f.key) && !richMap.has(f.key)&&mode!=="parents"))) return {error:"schema_changed"};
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
      if(mode==="parents" && rank(f)>3)continue;
      if(mode==="parents" && (map.get(f.key).disabled||map.get(f.key).getAttribute?.("aria-busy")==="true"))return {pending:true};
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
        if (e.tagName==="SELECT" && !Array.from(e.options).some(o=>!o.disabled&&o.value===f.value)) {if(mode==="parents")return {pending:true};skipped++;continue;}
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
