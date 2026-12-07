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
