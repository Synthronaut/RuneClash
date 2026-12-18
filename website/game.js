const el=id=>document.getElementById(id);
const sites=[
[['Zamorak',11,13,'Goblins and imps guard the northwestern roads.'],['Saradomin',87,87,'Yaks and stags roam the southeastern pastures.'],['Snowmelt',11,87,'Moss Guardian → Giant Roc → Commander Zilyana'],['Ashpeak',89,13,'Scorpia → Cerberus → K’ril Tsutsaroth → Corporeal Beast'],['River island',50,50,'General Graardor → Callisto → Crystalline Hunllef']],
[['Drowned halls',27,27,'Dagannoth Rex → Dagannoth Prime → Dagannoth Supreme'],['Monkey court',73,73,'Demonic gorilla → Glough → Ba-Ba'],['Grotto',12,88,'Bryophyta → Ice Queen → Hespori'],['Cinder crypt',88,12,'Obor → Vet’ion → Sarachnis'],['Dragon vault',50,50,'King Black Dragon → Vorkath → Araxxor']]];
function selectLayer(n){
 el('surface').setAttribute('aria-pressed',n===0);el('caves').setAttribute('aria-pressed',n===1);
 el('terrain').src='media/map'+n+'.png';el('terrain').alt=n?'Underworld tunnels':'Surface battlefield';
 el('pins').replaceChildren();
 sites[n].forEach(([name,x,y,desc],i)=>{
  const pin=document.createElement('button');pin.className='pin';pin.style.left=x+'%';pin.style.top=y+'%';
  const label=document.createElement('span');label.textContent=name;pin.append(label);
  pin.onclick=()=>{for(const b of el('pins').children)b.setAttribute('aria-pressed',b===pin);el('place').textContent=name;el('desc').textContent=desc};
  el('pins').append(pin);if(i===4)pin.click();
 });
}
el('surface').onclick=()=>selectLayer(0);el('caves').onclick=()=>selectLayer(1);selectLayer(0);
fetch('media/kits.txt').then(r=>r.text()).then(data=>{
 const kits=data.trim().split(/\r?\n/).map(line=>line.split('|'));
 for(const group of new Set(kits.map(k=>k[0]))){
  const b=document.createElement('button');b.textContent=group;el('groups').append(b);
  b.onclick=()=>{
   for(const tab of el('groups').children)tab.setAttribute('aria-pressed',b===tab);
   el('classes').replaceChildren();
   for(const [,name,about,skills,worn] of kits.filter(k=>k[0]===group)){
    const card=document.createElement('article'),icon=document.createElement('img');
    icon.src='media/'+worn.split(/[,x]/)[0]+'.png';icon.alt='';card.append(icon);
    for(const [tag,text] of [['h3',name],['p',about],['small',skills.split(',').join(' · ')]]){const child=document.createElement(tag);child.textContent=text;card.append(child)}
    el('classes').append(card);
   }
  };
 }
 el('groups').firstChild.click();
}).catch(()=>el('classes').textContent='The full list is available in the game draft.');
