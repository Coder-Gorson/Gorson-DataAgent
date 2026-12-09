// Read-only source inspection; writes evidence only under evidence/S3.
const fs=require('fs'),path=require('path'),cp=require('child_process'),crypto=require('crypto');
const root=process.cwd(), out=path.join(root,'evidence/S3'), src=path.join(root,'target/s2-27e7baa/source');
const sha='27e7baa85db868a7364a977031f8f705d5988f1c';
const git=(...a)=>cp.execFileSync('git',a,{cwd:root,maxBuffer:32*1024*1024});
const hash=b=>crypto.createHash('sha256').update(b).digest('hex');
const blob=b=>crypto.createHash('sha1').update(Buffer.from(`blob ${b.length}\0`)).update(b).digest('hex');
const entries=git('ls-tree','-rz',sha).toString().split('\0').filter(Boolean).map(s=>{let [meta,p]=s.split('\t');return {path:p,oid:meta.split(' ')[2]}});
let result={sha,rootHead:git('rev-parse','HEAD').toString().trim(),branch:git('branch','--show-current').toString().trim(),source:src,sourceHasGit:fs.existsSync(path.join(src,'.git')),stagedDiffSha256:hash(git('diff','--no-textconv','--cached','--binary')),trackedDiffSha256:hash(git('diff','--no-textconv','--binary')),exact:0,crlfOnly:0,mismatches:[],files:entries.length};
for(const e of entries){let p=path.join(src,e.path);if(!fs.existsSync(p)){result.mismatches.push(e.path+': missing');continue}let b=fs.readFileSync(p);if(blob(b)===e.oid)result.exact++;else if(blob(Buffer.from(b.toString().replace(/\r\n/g,'\n')))===e.oid)result.crlfOnly++;else result.mismatches.push(e.path);}
function walk(p){return fs.readdirSync(p,{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(path.join(p,e.name)):[path.join(p,e.name)]);}
let refs=walk(path.join(root,'docs/参考资料')).map(p=>({path:path.relative(root,p).replaceAll('\\','/'),sha256:hash(fs.readFileSync(p))}));result.referenceFiles=refs;
fs.writeFileSync(path.join(out,'baseline-verification.json'),JSON.stringify(result,null,2));
let files=entries.filter(e=>/\.(java|xml|vue|ts|sql|txt|json)$/.test(e.path)&&!e.path.includes('/test/')).map(e=>{let text=fs.readFileSync(path.join(src,e.path),'utf8');let pkg=text.match(/^package (.*);/m)?.[1];return {path:e.path,lines:text.split(/\r?\n/).length,sha256:hash(fs.readFileSync(path.join(src,e.path))),class:pkg?pkg+'.'+path.basename(e.path,'.java'):null,text};});
fs.writeFileSync(path.join(out,'source-index.json'),JSON.stringify(files.map(({text,...x})=>x),null,2));
let config=files.find(x=>x.path.endsWith('/DataAgentConfiguration.java')).text;
const keys=[...config.matchAll(/keyStrategyHashMap.put\((\w+), KeyStrategy.REPLACE\)/g)].map(m=>m[1]);
const nodes=[...config.matchAll(/\.addNode\((\w+), nodeBeanUtil.getNodeBeanAsync\((\w+).class\)\)/g)].map(m=>({key:m[1],class:m[2]}));
const normal=[...config.matchAll(/\.addEdge\((\w+), (\w+)\)/g)].map(m=>({from:m[1],to:m[2]}));
const conditional=[...config.matchAll(/\.addConditionalEdges\((\w+),[\s\S]*?Map.of\(([\s\S]*?)\)\)/g)].map(m=>{const tokens=m[2].replace(/\/\/[^\n]*/g,'').match(/\b[A-Z][A-Z_]+\b/g);return {from:m[1],targets:tokens.filter((_,i)=>i%2===1)}});
fs.writeFileSync(path.join(out,'graph-inventory.json'),JSON.stringify({keys,nodes,normal,conditional,expandedEdges:normal.length+conditional.reduce((s,e)=>s+e.targets.length,0)},null,2));
const constants=files.find(x=>x.path.endsWith('/constant/Constant.java')).text;
const usage={};for(const k of keys.concat(['human_next_node','DATASOURCE_ID','SCHEMA_RECALL_NODE_OUTPUT'])){usage[k]={value:constants.match(new RegExp('String '+k+' = "([^"]+)"'))?.[1]||k,uses:[]};for(const f of files.filter(f=>f.path.endsWith('.java'))){f.text.split(/\r?\n/).forEach((s,i)=>{if(s.includes(k)&&!s.trim().startsWith('import '))usage[k].uses.push({file:f.path,line:i+1,code:s.trim()});});}}
fs.writeFileSync(path.join(out,'state-usage.json'),JSON.stringify(usage,null,2));
console.log(JSON.stringify({...result,referenceFiles:refs.length,keys:keys.length,nodes:nodes.length,normal:normal.length,conditional:conditional.length,expandedEdges:normal.length+conditional.reduce((s,e)=>s+e.targets.length,0),indexedFiles:files.length},null,2));

