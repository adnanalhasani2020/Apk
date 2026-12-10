const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');
class Input {
 constructor(id,type,value){this.id=id;this.name=id;this.type=type;this._value=value;this._checked=false;this.tagName="INPUT";this.isConnected=true;this.autocomplete="";this.placeholder="";}
 get value(){return this._value} set value(v){this._value=v}
 get checked(){return this._checked} set checked(v){this._checked=v}
 getClientRects(){return [1]} dispatchEvent(){}
}
const name=new Input("claimText","text","sample");
const pass=new Input("token","text","secret");
const flag=new Input("flag","checkbox","on");flag.checked=true;
const fields=[name,pass,flag];
const location={protocol:"https:",hostname:"judg.moj.gov.ye",port:"8065",pathname:"/test-form",search:""};
const document={querySelector:()=>null,querySelectorAll:s=>s==="input,textarea,select"?fields:[]};
const run=vm.runInNewContext(fs.readFileSync(path.join(__dirname,"../app/src/main/assets/forms.js"),"utf8"),{location,document,HTMLInputElement:Input,Event:class {}});
const snap=run("capture");
assert.equal(snap.fields.length,2);
assert.ok(!JSON.stringify(snap).includes("secret"));
assert.ok(!JSON.stringify(run("schema")).includes("sample"));
name.value="";flag.checked=false;
assert.equal(run("restore",snap).restored,2);
assert.equal(name.value,"sample");assert.equal(flag.checked,true);
assert.equal(run("restore",{page:"/wrong",fields:snap.fields}).error,"page");
assert.equal(run("restore",{page:snap.page,fields:[{key:"bad",value:"x"}]}).error,"schema_changed");
location.pathname="/UsersTbs/Create";assert.equal(run("capture").error,"auth");
location.pathname="/test-form";location.hostname="example.org";assert.equal(run("capture").error,"origin");
console.log("Synthetic form checks passed.");

location.hostname="judg.moj.gov.ye";
const editors=["lawsDetlsEditor","lawsResEditor","plaReqEditor"].map(id=>({
 id,innerText:"سطر أول\n<نص>",isConnected:true,getAttribute:()=>null,closest:()=>null,getClientRects:()=>[1],dispatchEvent(){}
}));
document.querySelectorAll=s=>s==="input,textarea,select"?fields:
 s==="[contenteditable=true]"?editors:s==="input[type=file]"?[1,2,3]:s==="iframe"?[1]:[];
const select=(id,n,v)=>{
 const e=new Input(id,"select-one",v);e.tagName="SELECT";e.name=n;e.options=[{value:v}];return e;
};
const type=select("Lawsuit_LawsTypeNo","Lawsuit.LawsTypeNo","1");
const side=select("Side1No","Lawsuit.Side1No","2");
const child=select("Side2No","Lawsuit.Side2No","3");
const form=vm.runInNewContext(fs.readFileSync(path.join(__dirname,"../app/src/main/assets/forms.js"),"utf8"),
 {location,document,HTMLInputElement:Input,HTMLSelectElement:Input,Event:class {}});
fields.splice(0,fields.length,child,side,type,new Input("themeRadios","radio","dark"),new Input("layoutRadios","radio","fixed"));
for(const group of ["Plaintiffs","Defendants","Attachments"])for(const i of [0,1]){
 const key=group==="Attachments"?"AttName":"LitName";
 const e=new Input(group+"_"+i+"__"+key,"text","تجربة "+i);
 e.name=group+"["+i+"]."+key;fields.push(e);
}
const saved=form("capture");
assert.deepEqual(Array.from(saved.rows),[2,2,2]);
assert.equal(saved.fields.length,12);
assert.equal(form("schema").unsupported.fileInputs,3);
assert.equal(form("schema").unsupported.frames,1);
assert.ok(!JSON.stringify(form("schema")).includes("تجربة"));
const row=fields.pop();type.value=side.value=child.value="";
assert.equal(form("parents",saved).error,"rows");
assert.equal(type.value,"");fields.push(row);
row.value="";editors.forEach(e=>e.innerText="");
child.disabled=true;
assert.equal(form("parents",saved).pending,true);assert.equal(type.value,"1");assert.equal(side.value,"");
form("parents",saved);assert.equal(side.value,"2");
assert.equal(form("parents",saved).pending,true);
child.disabled=false;child.options=[];
assert.equal(form("parents",saved).pending,true);assert.equal(child.value,"");
child.options=[{value:"3"}];form("parents",saved);
assert.equal(form("parents",saved).pending,false);
assert.equal(form("restore",saved).restored,12);
assert.equal(form("verify",saved).skipped,0);
assert.equal(editors[2].innerText,"سطر أول\n<نص>");
row.value="";assert.equal(form("verify",saved).skipped,1);
console.log("Lawsuit draft checks passed");

const copy=form("offline");
assert.ok(copy.fields.every(f=>f.meta.label));
assert.ok(copy.fields.some(f=>f.meta.options?.length));
const local={page:"local",starter:true,rows:[2,2,0],fields:[
 {key:JSON.stringify(["","Plaintiffs[0].LitName","text",""]),value:"اختبار محلي"},
 {key:JSON.stringify(["rich-text","plaReqEditor"]),value:"طلب تجريبي"}
]};
assert.equal(form("restore",local).restored,2);
assert.equal(form("verify",local).restored,2);
assert.equal(form("restore",{...local,rows:[1,2,0]}).error,"rows");
assert.equal(form("restore",{...local,starter:false}).error,"page");
location.pathname="/login";
assert.equal(form("offline").error,"auth");

location.pathname="/Lawsuit/Create";
const plaintiff=fields.find(e=>e.name==="Plaintiffs[0].LitName");
plaintiff.getAttribute=k=>({"maxlength":"70","minlength":"3","data-val-required":"مطلوب"}[k]);
const rules=form("offline").fields.find(f=>JSON.parse(f.key)[1]===plaintiff.name).meta;
assert.equal(rules.max,70);assert.equal(rules.min,3);assert.ok(rules.required);
let submit,stored,notices=[];
const oldQuery=document.querySelectorAll;
document.querySelectorAll=s=>s.startsWith(".alert")?notices:oldQuery(s);
plaintiff.form={addEventListener:(n,fn)=>{if(n==="submit")submit=fn}};
const tracker=vm.runInNewContext(fs.readFileSync(path.join(__dirname,"../app/src/main/assets/forms.js"),"utf8"),
 {location,document,window:{},sessionStorage:{getItem:()=>stored,removeItem:()=>stored=null,setItem:(k,v)=>stored=v}});
const token={nonce:"abc"};
assert.ok(tracker("arm",token).armed);
notices=[{getClientRects:()=>[1],textContent:"تم حفظ الدعوى بنجاح"}];
assert.equal(tracker("result",token).state,undefined);
submit();
assert.equal(tracker("result",token).state,"unknown");
notices[0].textContent="تم الحفظ";
assert.equal(tracker("result",token).state,"unknown");
notices[0].textContent="فشل حفظ الدعوى";
assert.equal(tracker("result",token).state,"failed");
notices[0].textContent="تم تسجيل الدعوى بنجاح";
assert.equal(tracker("result",token).state,"saved");
assert.equal(tracker("result",{nonce:"other"}).state,undefined);

location.href="https://judg.moj.gov.ye:8065/Home";location.origin="https://judg.moj.gov.ye:8065";
let links=[];
const nav=vm.runInNewContext(fs.readFileSync(path.join(__dirname,"../app/src/main/assets/forms.js"),"utf8"),{location,URL,document:{querySelector:()=>null,querySelectorAll:s=>s==="a[href]"?links:[]}});
const link=(textContent,href)=>({textContent,getAttribute:()=>href,hasAttribute:()=>false});
links=[link("الدعاوى","/Cases"),link("إنشاء دعوى","https://other.example/create")];
assert.equal(nav("route",{step:0}).step,1);
links.push(link(" + إنشاء دعوى","/Cases/Create"));
assert.equal(nav("route",{step:1}).step,2);
assert.equal(nav("route",{step:2}).target,undefined);
let clicks=0;
plaintiff.form.querySelectorAll=()=>[{getClientRects:()=>[1],getAttribute:()=>null,textContent:"إضافة مدعي",click:()=>clicks++}];
assert.ok(tracker("expand",{rows:[3,2],starter:true}).added);
assert.ok(tracker("expand",{rows:[3,2],starter:true}).pending);
assert.equal(clicks,1);

const province=select("province","Province","2"),district=select("district","District","4");
fields.push(province,district);
province.getAttribute=k=>k==="onchange"?"refresh()":null;
location.pathname="/Lawsuits/CreateCombined";
const dependent=form("offline");
assert.equal(dependent.fields.find(x=>JSON.parse(x.key)[0]==="province").meta.linked,true);
province.value="";district.value="";district.options=[];
assert.equal(form("parents",dependent).pending,true);
assert.equal(province.value,"2");
assert.equal(form("parents",dependent).pending,true);
assert.equal(district.value,"");
district.options=[{value:"4"}];
assert.equal(form("parents",dependent).pending,true);
assert.equal(form("parents",dependent).pending,false);
assert.equal(district.value,"4");
