import fs from 'node:fs';
import path from 'node:path';
import {pathToFileURL} from 'node:url';
import {createHash} from 'node:crypto';
const [source,coreFile,out]=process.argv.slice(2);
if(!source||!coreFile||!out)throw Error('Usage: node export-campus-draft.mjs draft.json calibrator/core.mjs output-dir');
const raw=fs.readFileSync(source),draft=JSON.parse(raw.toString('utf8').replace(/^\uFEFF/,''));
if(draft.schemaVersion!==1||draft.sourceCrs!=='WGS84')throw Error('Expected WGS84 draft version 1');
const mapping={reg_north_side:['campus','NORTH'],reg_east_side:['campus','EAST'],reg_south_side:['campus','SOUTH'],reg_whole_campus:['school','NORTH'],door_east:['fog','EAST']};
const corrections=[];
for(const f of draft.features){const m=mapping[f.entityId];if(m&&(f.purpose!==m[0]||f.zone!==m[1])){corrections.push({id:f.entityId,before:{purpose:f.purpose,zone:f.zone},after:{purpose:m[0],zone:m[1]}});[f.purpose,f.zone]=m;}}
const {project}=await import(pathToFileURL(path.resolve(coreFile)));
const candidate=project(draft.features);
candidate.review={sourceSha256:createHash('sha256').update(raw).digest('hex'),corrections,fieldVerified:false};
fs.mkdirSync(out,{recursive:true});
for(const [name,value]of [['draft.normalized.json',draft],['candidate.json',candidate]])fs.writeFileSync(path.join(out,name),JSON.stringify(value,null,2));
console.log(JSON.stringify({features:draft.features.length,doors:candidate.doors.length,regions:candidate.regions.length,corrections}));
