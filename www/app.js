const $ = s => document.querySelector(s);
const $$ = s => [...document.querySelectorAll(s)];
const uid = () => crypto.randomUUID ? crypto.randomUUID() : Date.now().toString(36)+Math.random().toString(36).slice(2);
const cats = ['مانتو','کت','شومیز','شلوار','پیراهن مجلسی','پالتو','پانچ و شنل','جلیقه / وست','تاپ','سایر'];
const methods = ['متریک','مولر','گرلاوین','متد شخصی','سایر'];
let editing = null, editorType = null;
const esc = s => String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
function toast(t){const e=$('#toast');e.textContent=t;e.classList.add('show');setTimeout(()=>e.classList.remove('show'),2400)}
function showTab(name){$$('.view').forEach(x=>x.classList.toggle('active',x.id===name));$$('.tab').forEach(x=>x.classList.toggle('active',x.dataset.tab===name));}
$$('.tab').forEach(b=>b.onclick=()=>showTab(b.dataset.tab));
function field(label,name,value='',type='text',extra=''){return `<div class="field"><label>${label}</label><input name="${name}" type="${type}" value="${esc(value)}" ${extra}></div>`}
function area(label,name,value=''){return `<div class="field"><label>${label}</label><textarea name="${name}">${esc(value)}</textarea></div>`}
function selectField(label,name,opts,value=''){return `<div class="field"><label>${label}</label><select name="${name}">${opts.map(o=>`<option value="${esc(o)}" ${o===value?'selected':''}>${esc(o)}</option>`).join('')}</select></div>`}
function openEditor(type,obj=null,extra={}){
 editorType=type;editing=obj;const body=$('#modalBody');let html='';
 if(type==='cover'){html=field('نام کاور','name',obj?.name)+field('سایز','size',obj?.size||'','text','placeholder="مثلاً ۴۲"')+area('توضیحات / محل نگهداری','notes',obj?.notes)}
 if(type==='client'){html=field('نام مشتری','name',obj?.name)+field('شماره تماس (اختیاری)','phone',obj?.phone||'','tel')+area('یادداشت','notes',obj?.notes)}
 if(type==='pattern'){
  html=selectField('کاور','coverId',extra.covers.map(c=>c.id+'|'+c.name+' - '+c.size),obj?extra.covers.find(c=>c.id===obj.coverId)?.id+'|'+(extra.covers.find(c=>c.id===obj.coverId)?.name||'')+' - '+(extra.covers.find(c=>c.id===obj.coverId)?.size||''):extra.covers[0]?.id+'|'+extra.covers[0]?.name+' - '+extra.covers[0]?.size);
  html+=field('نام الگو','name',obj?.name)+selectField('دسته لباس','category',cats,obj?.category||cats[0])+selectField('متد رسم','method',methods,obj?.method||methods[0])+field('متد دلخواه / توضیح متد','methodDetail',obj?.methodDetail||'')+area('توضیحات الگو','description',obj?.description)+`<div class="field"><label>عکس الگوی کاغذی</label><input name="photo" type="file" accept="image/*" capture="environment"><small class="muted">در صورت انتخاب عکس جدید، عکس قبلی جایگزین می‌شود.</small></div>`;
 }
 if(type==='usage'){
  html=selectField('مشتری','clientId',extra.clients.map(c=>c.id+'|'+c.name),extra.clients[0]?.id+'|'+extra.clients[0]?.name)+field('تاریخ پرو','date',new Date().toISOString().slice(0,10),'date')+selectField('مرحله پرو','stage',['پرو اول','پرو دوم','پرو نهایی','اصلاح بعد از تحویل'], 'پرو اول')+selectField('نتیجه الگو','rating',['عالی','اصلاح جزئی','اصلاح اساسی'],'عالی')+area('اصلاحات و نکات پرو','corrections')+`<div class="field"><label>عکس لباس در پرو (امکان انتخاب چند عکس)</label><input name="photos" type="file" accept="image/*" capture="environment" multiple></div>`;
 }
 $('#modalTitle').textContent=({cover:'ثبت کاور',client:'ثبت مشتری',pattern:'ثبت الگو',usage:'ثبت سابقه پرو'})[type];
 body.innerHTML=html;$('#editor').showModal();
}
$('#cancelEditor').onclick=()=>$('#editor').close();
$('#newCover').onclick=()=>openEditor('cover');
$('#newClient').onclick=()=>openEditor('client');
$('#newPattern').onclick=async()=>{const covers=await StoreDB.all('covers');if(!covers.length)return toast('ابتدا یک کاور بساز');openEditor('pattern',null,{covers})};
async function submitEditor(e){
 e.preventDefault();const f=new FormData(e.target);const val=n=>f.get(n)||'';const now=new Date().toISOString();
 try{
  if(editorType==='cover'){await StoreDB.put('covers',{id:editing?.id||uid(),name:val('name').trim(),size:val('size').trim(),notes:val('notes').trim(),createdAt:editing?.createdAt||now,updatedAt:now})}
  if(editorType==='client'){await StoreDB.put('clients',{id:editing?.id||uid(),name:val('name').trim(),phone:val('phone').trim(),notes:val('notes').trim(),createdAt:editing?.createdAt||now})}
  if(editorType==='pattern'){
   const coverId=val('coverId').split('|')[0];let photo=editing?.photo||null;const file=f.get('photo');if(file&&file.size)photo=file;
   await StoreDB.put('patterns',{id:editing?.id||uid(),coverId,name:val('name').trim(),category:val('category'),method:val('method'),methodDetail:val('methodDetail').trim(),description:val('description').trim(),photo,createdAt:editing?.createdAt||now,updatedAt:now});
  }
  if(editorType==='usage'){
   const photos=[...f.getAll('photos')].filter(x=>x&&x.size);
   await StoreDB.put('usages',{id:uid(),patternId:extraPatternId,clientId:val('clientId').split('|')[0],date:val('date'),stage:val('stage'),rating:val('rating'),corrections:val('corrections').trim(),photos,createdAt:now});
  }
  $('#editor').close();toast('اطلاعات ذخیره شد');await refresh();
 }catch(err){console.error(err);toast('ذخیره انجام نشد: '+err.message)}
}
let extraPatternId=null;
$('#editorForm').addEventListener('submit',submitEditor);
async function remove(store,id){if(!confirm('از حذف این مورد مطمئنی؟'))return;await StoreDB.del(store,id);await refresh();toast('حذف شد')}
async function editCover(id){const x=await StoreDB.get('covers',id);openEditor('cover',x)}
async function editClient(id){const x=await StoreDB.get('clients',id);openEditor('client',x)}
async function editPattern(id){const [x,covers]=await Promise.all([StoreDB.get('patterns',id),StoreDB.all('covers')]);openEditor('pattern',x,{covers})}
async function addUsage(id){const [clients,pattern]=await Promise.all([StoreDB.all('clients'),StoreDB.get('patterns',id)]);if(!clients.length)return toast('ابتدا مشتری را ثبت کن');extraPatternId=id;openEditor('usage',null,{clients});$('#modalTitle').textContent='ثبت سابقه پرو: '+pattern.name}
async function renderCovers(){
 const [covers,patterns]=await Promise.all([StoreDB.all('covers'),StoreDB.all('patterns')]);const q=$('#coverSearch').value.toLowerCase();
 const list=covers.filter(c=>(c.name+' '+c.size+' '+c.notes).toLowerCase().includes(q));
 $('#coverList').innerHTML=list.length?list.map(c=>`<article class="item"><div><h3>${esc(c.name)} <span class="muted">· سایز ${esc(c.size)}</span></h3><div class="muted">${esc(c.notes||'بدون توضیحات')}<br>${patterns.filter(p=>p.coverId===c.id).length} الگو</div></div><div class="item-actions"><button class="small" onclick="viewCover('${c.id}')">دیدن الگوها</button><button class="small" onclick="editCover('${c.id}')">ویرایش</button><button class="small" onclick="remove('covers','${c.id}')">حذف</button></div></article>`).join(''):'<div class="empty">کاوری پیدا نشد. اولین کاورت را اضافه کن.</div>';
}
window.viewCover=async id=>{$('#patternSearch').value='';showTab('patterns');const p=await StoreDB.get('covers',id);$('#patternSearch').value=p?.name||'';await renderPatterns(id)};
async function renderPatterns(onlyCover=null){
 const [patterns,covers,usages]=await Promise.all([StoreDB.all('patterns'),StoreDB.all('covers'),StoreDB.all('usages')]);
 const q=$('#patternSearch').value.toLowerCase(),cat=$('#categoryFilter').value,met=$('#methodFilter').value;
 const cv=id=>covers.find(c=>c.id===id);const list=patterns.filter(p=>{const c=cv(p.coverId);return(!onlyCover||p.coverId===onlyCover)&&(!cat||p.category===cat)&&(!met||p.method===met)&&[p.name,p.category,p.method,p.methodDetail,p.description,c?.name,c?.size].join(' ').toLowerCase().includes(q)});
 $('#patternList').innerHTML=list.length?list.map(p=>{const c=cv(p.coverId),count=usages.filter(u=>u.patternId===p.id).length;return `<article class="item">${p.photo?`<img class="thumb" src="${URL.createObjectURL(p.photo)}" alt="">`:''}<div style="flex:1"><h3>${esc(p.name)}</h3><div class="muted">${esc(p.category)} · سایز ${esc(c?.size||'؟')} · ${esc(p.method)} ${esc(p.methodDetail)}<br>کاور: ${esc(c?.name||'حذف‌شده')} · ${count} سابقه پرو<br>${esc(p.description||'')}</div></div><div class="item-actions"><button class="small" onclick="addUsage('${p.id}')">+ سابقه پرو</button><button class="small" onclick="showHistory('${p.id}')">سوابق</button><button class="small" onclick="editPattern('${p.id}')">ویرایش</button><button class="small" onclick="remove('patterns','${p.id}')">حذف</button></div></article>`}).join(''):'<div class="empty">الگویی مطابق جست‌وجو پیدا نشد.</div>';
}
window.addUsage=addUsage;window.editCover=editCover;window.editClient=editClient;window.editPattern=editPattern;window.remove=remove;
window.showHistory=async id=>{const [usages,clients]=await Promise.all([StoreDB.all('usages'),StoreDB.all('clients')]);const rows=usages.filter(u=>u.patternId===id).sort((a,b)=>b.date.localeCompare(a.date));alert(rows.length?rows.map(u=>`${u.date} | ${clients.find(c=>c.id===u.clientId)?.name||'مشتری حذف‌شده'} | ${u.stage} | ${u.rating}\n${u.corrections||'بدون توضیحات'}`).join('\n\n'):'برای این الگو سابقه‌ای ثبت نشده است')};
async function renderClients(){const [clients,usages]=await Promise.all([StoreDB.all('clients'),StoreDB.all('usages')]);const q=$('#clientSearch').value.toLowerCase();const list=clients.filter(c=>(c.name+' '+c.phone).toLowerCase().includes(q));$('#clientList').innerHTML=list.length?list.map(c=>`<article class="item"><div><h3>${esc(c.name)}</h3><div class="muted">${esc(c.phone||'بدون شماره')} · ${usages.filter(u=>u.clientId===c.id).length} سابقه پرو<br>${esc(c.notes||'')}</div></div><div class="item-actions"><button class="small" onclick="editClient('${c.id}')">ویرایش</button><button class="small" onclick="remove('clients','${c.id}')">حذف</button></div></article>`).join(''):'<div class="empty">مشتری‌ای ثبت نشده است.</div>'}
async function renderSearch(){const [ps,cs,us]=await Promise.all([StoreDB.all('patterns'),StoreDB.all('covers'),StoreDB.all('usages')]);const q=$('#globalSearch').value.trim().toLowerCase();if(!q){$('#searchResults').innerHTML='';return}const list=ps.filter(p=>{const c=cs.find(x=>x.id===p.coverId);const terms=q.replace(/وست/g,'جلیقه').replace(/جلیقه/g,'جلیقه');return [p.name,p.category,p.category==='جلیقه / وست'?'جلیقه وست':'',p.method,p.methodDetail,p.description,c?.name,c?.size].join(' ').toLowerCase().includes(terms)||((q.includes('وست')||q.includes('جلیقه'))&&p.category==='جلیقه / وست')});$('#searchResults').innerHTML=list.length?list.map(p=>{const c=cs.find(x=>x.id===p.coverId);return `<article class="item"><div><h3>${esc(p.name)}</h3><div class="muted">${esc(p.category)} · سایز ${esc(c?.size||'؟')} · کاور ${esc(c?.name||'؟')} · ${esc(p.method)}</div></div><span class="muted">${us.filter(u=>u.patternId===p.id).length} پرو</span></article>`}).join(''):'<div class="empty">نتیجه‌ای پیدا نشد.</div>'}
async function refresh(){
 const [c,p,l,u]=await Promise.all(['covers','patterns','clients','usages'].map(s=>StoreDB.all(s)));
 $('#statCovers').textContent=c.length.toLocaleString('fa-IR');$('#statPatterns').textContent=p.length.toLocaleString('fa-IR');$('#statClients').textContent=l.length.toLocaleString('fa-IR');$('#statUsages').textContent=u.length.toLocaleString('fa-IR');
 const cat=$('#categoryFilter'),met=$('#methodFilter');if(cat.options.length===1)cats.forEach(x=>cat.add(new Option(x,x)));if(met.options.length===1)methods.forEach(x=>met.add(new Option(x,x)));
 await Promise.all([renderCovers(),renderPatterns(),renderClients(),renderSearch()]);
}
['#coverSearch','#patternSearch','#clientSearch','#globalSearch','#categoryFilter','#methodFilter'].forEach(s=>$(s).addEventListener('input',()=>{if(s==='#coverSearch')renderCovers();if(s==='#patternSearch'||s==='#categoryFilter'||s==='#methodFilter')renderPatterns();if(s==='#clientSearch')renderClients();if(s==='#globalSearch')renderSearch()}));
$('#exportBtn').onclick=async()=>{try{const data=await StoreDB.exportAll();const blob=new Blob([JSON.stringify(data)],{type:'application/json'});const a=document.createElement('a');a.href=URL.createObjectURL(blob);a.download='arzive-mozoon-backup-'+new Date().toISOString().slice(0,10)+'.json';a.click();URL.revokeObjectURL(a.href);toast('فایل پشتیبان آماده شد')}catch(e){toast('خطا در تهیه پشتیبان')}};
$('#importBtn').onclick=async()=>{const file=$('#importFile').files[0];if(!file)return toast('ابتدا فایل پشتیبان را انتخاب کن');if(!$('#replaceConfirm').checked)return toast('تأیید جایگزینی اطلاعات الزامی است');try{const data=JSON.parse(await file.text());await StoreDB.importAll(data);await refresh();toast('بازیابی با موفقیت انجام شد')}catch(e){toast('بازیابی ناموفق: '+e.message)}};
(async()=>{try{await StoreDB.open();await refresh();if('serviceWorker'in navigator&&location.protocol.startsWith('http'))navigator.serviceWorker.register('./sw.js').catch(()=>{});}catch(e){console.error(e);toast('پایگاه داده باز نشد')}})();