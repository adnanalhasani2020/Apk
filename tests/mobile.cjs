const fs=require("node:fs"),cp=require("node:child_process"),os=require("node:os");
const dir=fs.mkdtempSync(os.tmpdir()+"/check-");
const source=fs.readFileSync("app/src/main/assets/forms.js","utf8");
for(const width of [320,360,412]){
 const sample=`<html dir="rtl"><meta charset="UTF-8"><body><form><div style="overflow:auto;width:100%"><table style="min-width:670px"><tbody><tr><th>اسم المدعي</th><td><input name="Plaintiffs[0].LitName" maxlength=70 required style="width:450px"></td><td>متبقي</td></tr><tr><td>المدعى عليه</td><td><div class="input-group"><input name="Defendants[0].LitName"></div></td></tr><tr><td>تاريخ</td><td><input type=date name=Date></td></tr></tbody></table></div></form>
 <script>
 const test=(function(location){return ${source}})(new URL("https://judg.moj.gov.ye:8065/Lawsuit/Create"));
 const wrapper=document.querySelector("div"),before=wrapper.scrollWidth>wrapper.clientWidth;
 test("layout");test("layout");document.body.appendChild(document.createElement("span"));
 const first=document.querySelector("input");
 first.value="عدنان";first.dispatchEvent(new Event("input"));
 queueMicrotask(()=>parent.document.body.dataset.result=JSON.stringify([before,wrapper.scrollWidth<=wrapper.clientWidth,document.querySelectorAll(".da-meter").length,document.querySelector(".da-meter").textContent.includes("65"),first.getBoundingClientRect().width<=innerWidth,test("offline").fields[2].meta.date]));
 </script></body></html>`;
 fs.writeFileSync(dir+"/inner.html",sample);
 fs.writeFileSync(dir+"/index.html",'<body><iframe width="'+width+'" src="inner.html"></iframe></body>');
 const result=cp.execFileSync('google-chrome',['--headless','--disable-dev-shm-usage','--allow-file-access-from-files','--user-data-dir='+dir+'/profile','--dump-dom','file://'+dir+'/index.html'],{encoding:'utf8',timeout:30000});
 console.log(width,result);
 if(!result.includes('[true,true,2,true,true,true]'))throw Error("Layout check failed");
}

for(const width of [320,360,412]){
 const sample=`<!doctype html><html dir=rtl><meta charset="UTF-8"><style>
 body{margin:18px} .table-responsive{overflow:auto} table{width:850px;min-width:800px;table-layout:fixed}
 th{width:48px;padding:12px;overflow-wrap:anywhere}td{width:140px}input{width:360px}
 td:before{content:attr(data-label)} .error{color:red}
 </style><body><form>
 ${["Plaintiffs","Defendants","Attachments"].map((g,i)=>{
 const titles=i===2?["نوع المستند","تاريخه ميلادي","تاريخه هجري - إجباري","مضمون المستند ووجه الاستدلال","عدد الصفحات","خيارات"]:
 [i===0?"اسم المدعي":"اسم المدعى عليه","الجنسية","الجنس","العمل","رقم الهاتف","العنوان","اسم الوكيل","خيارات"];
 return '<div class="table-responsive"><table><thead><tr>'+titles.map(t=>'<th>'+t+'</th>').join('')+'</tr></thead><tbody><tr>'+titles.map((t,k)=>
 '<td data-label="'+t+'">'+(k===titles.length-1?'<button type="button">إضافة</button>':
 (k===1?'<label>'+t+'</label>':'')+'<input name="'+g+'[0].'+(k?'field'+k:'LitName')+'" maxlength="70" type="'+(i===2&&k===0?'file':'text')+'">'+(i!==2&&k===0?'<small class="native">70 حرف متبقية</small><span class="error">مطلوب</span>':''))+'</td>').join('')+'</tr></tbody></table></div>';
 }).join("")}
 </form><script>
 const test=(function(location){return ${source}})(new URL("https://judg.moj.gov.ye:8065/Lawsuits/CreateCombined"));
 test("layout");test("layout");
 const table=document.querySelector("table"),copy=table.tBodies[0].rows[0].cloneNode(true);
 table.tBodies[0].appendChild(copy);
 queueMicrotask(()=>{
 const all=(s,fn)=>Array.from(document.querySelectorAll(s)).every(fn);
 const shown=e=>e.getClientRects().length>0;
 const checks=[
 all('thead th',e=>!shown(e)),all('.table-responsive',e=>e.scrollWidth<=e.clientWidth+1),
 all('td:first-child',e=>getComputedStyle(e,'::before').content.includes(e.dataset.label)),
 all('td:nth-child(2)',e=>getComputedStyle(e,'::before').content==="none"),
 all('input,button,.error',shown),all('.native',e=>!shown(e)),
 all('input[type=text]',e=>e.parentNode.querySelectorAll(".da-meter").length===1),
 all('input',e=>e.getBoundingClientRect().left>=0&&e.getBoundingClientRect().right<=innerWidth),
 document.querySelectorAll("table.da-panel").length===3,document.querySelectorAll(".error").length===3];
 parent.document.body.dataset.result=JSON.stringify(checks);
 });
 </script></body></html>`;
 fs.writeFileSync(dir+"/inner.html",sample);
 fs.writeFileSync(dir+"/index.html",'<body><iframe width="'+width+'" src="inner.html"></iframe></body>');
 const result=cp.execFileSync('google-chrome',['--headless','--disable-dev-shm-usage','--allow-file-access-from-files','--user-data-dir='+dir+'/profile','--dump-dom','file://'+dir+'/index.html'],{encoding:'utf8',timeout:30000});
 console.log(width,result);
 if(!result.includes(JSON.stringify(Array(10).fill(true))))throw Error("Arabic header regression");
}
