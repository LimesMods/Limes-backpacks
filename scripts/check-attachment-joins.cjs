const fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const root=path.resolve(__dirname,'../src/main/resources/assets/limesbackpacks/models/item');
const touching=(a,b)=>a.from.every((v,i)=>v<=b.to[i]+.001&&a.to[i]+.001>=b.from[i]);
const base=JSON.parse(fs.readFileSync(path.join(root,'backpack_hiking.json'))).elements.find(e=>e.name==='main_body');
for(const [rank,tier] of ['leather','copper','iron','gold','diamond','netherite'].entries()){
 const es=JSON.parse(fs.readFileSync(path.join(root,tier+'_backpack.json'))).elements;
 const body=es.find(e=>e.name==='main_body');
 assert(body,tier+': missing main_body');
 const depth=(.86+rank*.065)*[.90,.88,.86,.83,.80,.77][rank]*.95;
 const close=(a,b)=>Math.abs(a-b)<.002;
 assert(close(body.to[2]-body.from[2],(base.to[2]-base.from[2])*depth),'Slimmer tier depth');
 assert(close(body.to[0]-body.from[0],(base.to[0]-base.from[0])*(.90+rank*.055)),'Preserve body width');
 assert(close(body.to[1]-body.from[1],(base.to[1]-base.from[1])*(.88+rank*.035)*1.05),'Square fabric body retains the 5% height increase');
 assert(!es.some(e=>['main_body_shoulder','main_body_crown','front_pocket_rounded_top'].includes(e.name)),'No stepped body or pocket caps');
 assert(close(body.to[2],12.25+(base.to[2]-12.25)*depth),'Back surface remains anchored');
 console.log(tier+': PASS 5% taller body, unchanged width/depth');
}
for(const tier of ['iron','gold','diamond','netherite']) {
 const m=JSON.parse(fs.readFileSync(path.join(root,tier+'_backpack.json'))),es=m.elements;
 const get=name=>{
  const part=es.find(e=>e.name===name);
  assert(part, tier+': missing '+name);
  return part;
 };
 const join=(a,b)=>assert(touching(a,b),tier+': gap between '+a.name+' and '+b.name);
 const chain=parts=>parts.slice(1).forEach((part,i)=>join(parts[i],part));
 const panel=get('main_body');
 for(const texture of Object.values(m.textures))assert(texture.startsWith('limesbackpacks:item/'),'Item model must use one item atlas');
 for(const e of es)for(const f of Object.values(e.faces)){
  assert(m.textures[f.texture.slice(1)],tier+': unresolved texture on '+e.name);
  assert(f.uv.length===4 && f.uv.every(n=>Number.isFinite(n)&&n>=0&&n<=16),tier+': invalid UV on '+e.name);
 }

 const skin=name=>get('waterskin_'+name);
 assert.equal(m.textures.waterskin,'limesbackpacks:item/leather_waterskin_'+tier);
 for(const e of es.filter(e=>e.name.startsWith('waterskin_'))){
  for(const f of Object.values(e.faces))assert.equal(f.texture,'#waterskin',e.name);
 }
 chain(['base','lower','belly','belt','belly_top','upper','shoulder','taper','neck','collar','stopper'].map(skin));
 chain(['stopper','tether_cork','tether_bend','tether_corner','tether_drop','tether_bottom','tether_return','tether_collar','collar'].map(skin));
 chain([panel,skin('neck_anchor'),skin('collar')]);
 const belt=skin('belt');
 join(belt,panel);
 assert(Math.abs(belt.from[2]+belt.to[2]-panel.from[2]-panel.to[2])<.004,'Waterskin centered on body');
 assert(belt.to[2]<12.25 && belt.to[2]-belt.from[2]>3.2,'Waterskin depth and harness clearance');
 assert(!es.some(e=>e.name.startsWith('side_pocket_right')),'No pocket behind waterskin');
 assert(!es.some(e=>e.name==='lid_map_pocket'),'Remove unwanted upper pocket');

 if(tier!=='iron'){
  const roll=[8,1,0].map(i=>get('sleeping_bag_roll_'+i));
  const [bottom,core,top]=roll;
  chain(roll);
  join(bottom,panel);
  assert(Math.abs(bottom.from[1]-get('upper_front_panel').to[1]-.25)<.002,'Bedroll rests a quarter pixel above outer pocket');
  assert(Math.abs(core.to[2]-core.from[2]-3.75)<.002,'Keep full bedroll depth');
  assert(Math.abs(top.to[1]-bottom.from[1]-3.5)<.002 && top.to[1]>panel.to[1],'Full bedroll visible above lid');
  assert.equal(m.textures.rolled,'limesbackpacks:item/rolled_blanket_'+tier);
  assert.deepEqual(core.faces.north.uv,[.5,1,{gold:13,diamond:13.5,netherite:14}[tier],4.5]);
  const clasps=es.filter(e=>e.name.startsWith('bedroll_tie_clasp_')).sort((a,b)=>a.from[0]-b.from[0]);
  assert.equal(clasps.length,2,'Two bedroll clasps');
  for(const piece of roll)for(const f of Object.values(piece.faces))assert.equal(f.texture,'#rolled',piece.name);
  for(const side of [0,1]){
   const band=[8,1,0].map(i=>get('bedroll_tie_band_'+side+'_'+i));
   chain(band);
   join(band[1],clasps[side]);
   band.forEach((piece,i)=>join(piece,roll[i]));
   for(const e of band)for(const f of Object.values(e.faces))assert.equal(f.texture,'#rolled',e.name);
  }
 }
 if(tier==='netherite') {
  assert(!es.some(e=>e.name.startsWith('side_pocket_left')),'No pocket behind quiver');
  assert(get('quiver_base').from[0]<get('main_body').from[0],'Quiver on opposite side from waterskin');
  assert(touching(get('quiver_right'),get('main_body')),'Quiver sits against pack without a gap');
  assert.equal(get('quiver_base').from[1],get('main_body').from[1],'Quiver base aligns with pack base');
  assert(get('quiver_base').to[0]-get('quiver_base').from[0]>=2.5,'Larger quiver');
  assert(get('arrow_shaft_0').to[1]-get('quiver_front').to[1]>=4,'Longer exposed arrows');
  // The lower roll lip sits just inside the front rim. The opening and arrows must stay clear.
  const rim=new Set(['quiver_front','quiver_band_front_14','quiver_band_right_14']);
  for(const q of es.filter(e=>e.name.startsWith('quiver_'))){
   for(const roll of es.filter(e=>/^(sleeping_bag_|bedroll_)/.test(e.name))){
    if(roll.name==='sleeping_bag_roll_8' && rim.has(q.name)){
     assert(roll.to[2]-q.from[2]<=.11 && q.to[1]-roll.from[1]<=.36,'Only the shallow rim joint may overlap');
    }else{
     assert(!touching(q,roll),q.name+' must clear '+roll.name);
    }
   }
  }
  for(const arrow of es.filter(e=>e.name.startsWith('arrow_')))for(const roll of es.filter(e=>/^(sleeping_bag_|bedroll_)/.test(e.name)))assert(!touching(arrow,roll),'Arrows clear bedroll');
  for(const bracket of es.filter(e=>e.name.startsWith('quiver_mount_')))assert(touching(bracket,get('main_body'))&&touching(bracket,get('quiver_right')),'Quiver brackets attach both ends');
 }
 const lantern=es.filter(e=>e.name.startsWith('vanilla_lantern_'));
 if(['diamond','netherite'].includes(tier)) {
  assert(touching(get('lantern_leather_root'),get('front_pocket_back'))&&touching(get('lantern_leather_root'),get('lantern_mount')),'Sewn lantern root bridges hanger to front pocket');
  assert(Math.abs(get('lantern_leather_root').from[2]-(get('lantern_mount').from[2]-.2))<.002,'Root sits directly behind lantern handle');
  const intersects=(a,b)=>a.from.every((v,i)=>v<b.to[i]-.001&&a.to[i]>b.from[i]+.001);
  assert.equal(lantern.length,2,'Body and cap use vanilla horizontal faces');
  const top=get('lantern_handle_top');
  join(top,get('lantern_mount'));
  for(const side of ['front','back'])chain([get('vanilla_lantern_1'),get('lantern_handle_'+side),top]);
  const sides=['north','south','west','east'];
  const checkFaces=(name,expected,uv)=>{
   const faces=get(name).faces;
   assert.deepEqual(Object.keys(faces).sort(),[...expected].sort(),name);
   for(const f of Object.values(faces)){
    assert.equal(f.texture,'#lantern');
    assert.deepEqual(f.uv,uv,name);
    assert(!f.cullface);
   }
  };
  for(const side of sides)checkFaces('lantern_glow_'+side,[side],[0,3,6,8]);
  checkFaces('lantern_glow_band',sides,[1,1,5,2]);
  checkFaces('lantern_frame_body_upper',sides,[0,2,6,3]);
  checkFaces('lantern_frame_body_lower',sides,[0,8,6,9]);
  checkFaces('lantern_frame_cap_upper',sides,[1,0,5,1]);
  for(const l of lantern)for(const p of es.filter(e=>/^(main_body|upper_front_panel|lower_front_panel|front_pocket_back|side_pocket_left)/.test(e.name)))assert(!intersects(l,p),`${tier}: lantern must clear ${p.name}`);
  assert.equal(m.textures.lantern,'limesbackpacks:item/vanilla_lantern');
  const template=require('./vanilla-lantern-template.json');
  checkFaces('vanilla_lantern_0',['up','down'],template.elements[0].faces.up.uv);
  checkFaces('vanilla_lantern_1',['up'],template.elements[1].faces.up.uv);
 }
 console.log(tier+': PASS waterskin and tier attachments');
}
for(const tier of ['copper','iron','gold','diamond','netherite']){
 const es=JSON.parse(fs.readFileSync(path.join(root,tier+'_backpack.json'))).elements;
 assert(!es.some(e=>e.name==='flask_cover_tab'),'No decorative upper flask tab');
 assert(!es.some(e=>e.name.startsWith('copper_pocket_corner_')),'No copper side-pocket buttons');
 if(tier==='netherite'){
  const bars=es.filter(e=>e.name.startsWith('netherite_flap_corner_')&&!e.name.includes('_rise_')).sort((a,b)=>a.from[0]-b.from[0]);
  assert.equal(bars.length,2);
  bars.forEach((bar,i)=>{
   const rise=es.find(e=>e.name===bar.name.replace('corner_','corner_rise_'));
   assert(rise&&touching(bar,rise),'Corner upright joins its horizontal bar');
   assert(Math.abs(i===0 ? rise.from[0]-bar.from[0] : rise.to[0]-bar.to[0])<.002,'Corner uprights mirror at outer edges');
  });
 }
 const fittings=es.filter(e=>/^(reinforced_foot_|bedroll_tie_clasp_|canteen_buckle|quiver_keeper_|copper_pocket_corner_|netherite_flap_corner_)/.test(e.name)||e.name==='lid_reinforcement');
 for(const e of fittings)for(const f of Object.values(e.faces)){
  assert.equal(f.texture,'#armor');
  assert(f.uv[0]>=5&&f.uv[2]<=7&&f.uv[1]>=11.5&&f.uv[3]<=13.5,'Metal samples opaque armor chest');
 }
 for(const name of ['upper_front_trim','upper_front_buckle','side_pocket_left_leather_band','side_pocket_left_leather_tab']){
  const e=es.find(e=>e.name===name);if(!e)continue;
  const face=e.faces[name.startsWith('side_')?'west':'north'];
  assert.equal(face.texture,'#armor');
  assert.deepEqual(face.uv,tier==='netherite'?[5.5,12,6.5,13]:[5,12,6,13],'Fastening uses four by two chunky armor texels');
 }
 console.log(tier+': PASS armor metal on fittings and pocket fastenings');
}
