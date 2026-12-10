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
