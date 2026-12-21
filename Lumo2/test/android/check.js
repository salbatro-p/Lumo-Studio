const fs = require('fs'), validator = require('gltf-validator');
(async()=>{for(const f of process.argv.slice(2)){
const result=await validator.validateBytes(new Uint8Array(fs.readFileSync(f)),{maxIssues:2000,uri:f});
fs.writeFileSync(f+'.json',JSON.stringify(result,null,2));
const i=result.issues; console.log(f,i.numErrors,i.numWarnings,i.numInfos,i.numHints,JSON.stringify([...new Set(i.messages.map(m=>m.code))]));
console.log(i.messages.filter(m=>m.severity<2).slice(0,3));}})()
