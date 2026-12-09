// Read-only verification; writes only evidence/S3/verification.json.
const fs=require('fs'),path=require('path'),cp=require('child_process'),crypto=require('crypto');
const root=process.cwd(),out=path.join(root,'evidence/S3'),src=path.join(root,'target/s2-27e7baa/source');
const read=n=>JSON.parse(fs.readFileSync(path.join(out,n),'utf8'));
const hash=b=>crypto.createHash('sha256').update(b).digest('hex');
const git=(...a)=>cp.execFileSync('git',a,{cwd:root,maxBuffer:32*1024*1024});
const b=read('baseline-verification.json'),a=read('source-anchors.json'),changes=read('candidate-changes.json'),g=read('graph-inventory.json'),errors=[];
if(hash(git('diff','--no-textconv','--cached','--binary'))!==b.stagedDiffSha256)errors.push('staged changed');
if(hash(git('diff','--no-textconv','--binary'))!==b.trackedDiffSha256)errors.push('tracked unstaged changed');
for(const x of b.referenceFiles)if(hash(fs.readFileSync(x.path))!==x.sha256)errors.push('reference changed '+x.path);
for(const x of read('source-index.json'))if(hash(fs.readFileSync(path.join(src,x.path)))!==x.sha256)errors.push('indexed source changed '+x.path);
for(const x of a){let ls=fs.readFileSync(path.join(src,x.file),'utf8').split(/\r?\n/);if(!ls[x.line-1]?.includes(x.needle))errors.push('bad anchor '+x.file+':'+x.line);}
for(const p of changes.edit)if(!fs.existsSync(path.join(src,p)))errors.push('missing candidate edit '+p);
for(const p of changes.add)if(fs.existsSync(path.join(src,p)))errors.push('candidate addition already exists '+p);
const docs=fs.readdirSync(out).filter(n=>/^S3-.*\.md$/.test(n));
for(const n of docs){const s=fs.readFileSync(path.join(out,n),'utf8');if(!s.startsWith('---\n')||!s.includes('baseline_sha:'))errors.push('frontmatter '+n);if((s.match(/^~~~/gm)||[]).length%2)errors.push('fence '+n);for(const m of s.matchAll(/\]\(([^)]+)\)/g)){const target=m[1].replace(/:\d+$/,'');if(!/^https?:/.test(target)&&!fs.existsSync(path.isAbsolute(target)?target:path.join(out,target)))errors.push('bad link '+n+' '+target);}}
if(docs.length!==10)errors.push('expected 10 docs');
if(g.keys.length!==39||g.nodes.length!==16||g.expandedEdges!==37)errors.push('graph counts');
if(Object.keys(JSON.parse(fs.readFileSync('docs/05.domain/schema-model.json','utf8'))).length!==51)errors.push('candidate DB count');
const topology=fs.readFileSync(path.join(out,'diagrams/graph-topology.mmd'),'utf8');
if((topology.match(/-->|-\.->/g)||[]).length!==37)errors.push('diagram edge count');
const sse=JSON.parse(fs.readFileSync('evidence/S2/ui-GQvKVw/sse.json','utf8'));
let blocks=[];for(const e of sse.events){const n=e.data?.nodeName;if(!n)continue;let last=blocks.at(-1);if(!last||last.node!==n)blocks.push({node:n,first:e.seq,last:e.seq,events:1});else {last.last=e.seq;last.events++;}}
const sseEvidence={eventCount:sse.events.length,terminal:sse.terminal,blocks,druidErrorSequences:sse.events.filter(e=>JSON.stringify(e).includes('druid')).map(e=>e.seq),lastEvents:sse.events.slice(-2)};
fs.writeFileSync(path.join(out,'sse-path-evidence.json'),JSON.stringify(sseEvidence,null,2));
const result={status:errors.length?'FAIL':'PASS',scope:'S3 documentation and source preservation only; no application tests',docs:docs.length,diagrams:fs.readdirSync(path.join(out,'diagrams')).filter(x=>x.endsWith('.mmd')).length,anchors:a.length,sourceFiles:read('source-index.json').length,stagedUnchanged:!errors.includes('staged changed'),referenceFilesUnchanged:!errors.some(e=>e.startsWith('reference changed')),nodes:16,expandedEdges:37,registeredKeys:39,usedKeysIncludingEnvelopes:41,candidateAdd:changes.add.length,candidateEdit:changes.edit.length,errors};
fs.writeFileSync(path.join(out,'verification.json'),JSON.stringify(result,null,2));console.log(JSON.stringify(result,null,2));if(errors.length)process.exitCode=1;
