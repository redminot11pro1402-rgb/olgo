const $ = s => document.querySelector(s);
const $$ = s => [...document.querySelectorAll(s)];
const uid = () => crypto.randomUUID ? crypto.randomUUID() : Date.now().toString(36)+Math.random().toString(36).slice(2);
const cats = ['مانتو','کت','شومیز','شلوار','پیراهن مجلسی','پالتو','پانچ و شنل','جلیقه / وست','تاپ','سایر'];
const methods = ['متریک','مولر','گرلاوین','متد شخصی','سایر'];
let editing = null, editorType = null;
const esc = s => String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
function toast(t){const e=$('#toast');e.textContent=t;e.classList.add('show');setTimeout(()=>e.classList.remove('show'),2400)}
function jalaliToday(){
 return new Intl.DateTimeFormat('fa-IR-u-ca-persian',{year:'numeric',month:'2-digit',day:'2-digit'}).format(new Date()).replace(/\u200e/g,'');
}
function toLatinDigits(value){
 return String(value??'').replace(/[۰-۹]/g,d=>'۰۱۲۳۴۵۶۷۸۹'.indexOf(d)).replace(/[٠-٩]/g,d=>'٠١٢٣٤٥٦٧٨٩'.indexOf(d));
}
function normalizeJalaliDate(value){
 const v=toLatinDigits(value).trim().replace(/[.\-]/g,'/').replace(/\s/g,'');
 const m=v.match(/^(\d{4})\/(\d{1,2})\/(\d{1,2})$/);
 if(!m)return null;
 const y=m[1],mo=m[2].padStart(2,'0'),d=m[3].padStart(2,'0');
 if(+mo<1||+mo>12||+d<1||+d>31)return null;
 return `${y}/${mo}/${d}`;
}
function displayJalaliDate(value){
 if(!value)return '';
 const raw=String(value);
 if(/^\d{4}-\d{2}-\d{2}$/.test(raw)){
  const [y,m,d]=raw.split('-').map(Number);
  return new Intl.DateTimeFormat('fa-IR-u-ca-persian',{year:'numeric',month:'2-digit',day:'2-digit'}).format(new Date(Date.UTC(y,m-1,d,12)));
 }
 const normalized=normalizeJalaliDate(raw);
 return normalized?normalized.replace(/\d/g,d=>'۰۱۲۳۴۵۶۷۸۹'[Number(d)]):raw;
}

function showTab(name){$$('.view').forEach(x=>x.classList.toggle('active',x.id===name));$$('.tab').forEach(x=>x.classList.toggle('active',x.dataset.tab===name));}
$$('.tab').forEach(b=>b.onclick=()=>showTab(b.dataset.tab));
function field(label,name,value='',type='text',extra=''){return `<div class="field"><label>${label}</label><input name="${name}" type="${type}" value="${esc(value)}" ${extra}></div>`}
function area(label,name,value=''){return `<div class="field"><label>${label}</label><textarea name="${name}">${esc(value)}</textarea></div>`}
function selectField(label,name,opts,value=''){
 const normalized=opts.map(o=>typeof o==='string'?({value:o,label:o}):o);
 return `<div class="field"><label>${label}</label><select name="${name}">${normalized.map(o=>`<option value="${esc(o.value)}" ${String(o.value)===String(value)?'selected':''}>${esc(o.label)}</option>`).join('')}</select></div>`;
}
function openEditor(type,obj=null,extra={}){
 editorType=type;editing=obj;const body=$('#modalBody');let html='';
 if(type==='cover'){html=field('نام کاور','name',obj?.name)+field('سایز','size',obj?.size||'','text','placeholder="مثلاً ۴۲"')+area('توضیحات / محل نگهداری','notes',obj?.notes)}
 if(type==='client'){html=`<div class="field"><button type="button" class="ghost" id="pickDeviceContact">انتخاب از مخاطبین گوشی</button><small class="muted">فقط مخاطبی که انتخاب می‌کنی به فهرست مشتری‌های مزون اضافه می‌شود.</small></div>`+field('نام مشتری','name',obj?.name)+field('شماره تماس (اختیاری)','phone',obj?.phone||'','tel')+area('یادداشت','notes',obj?.notes)}
 if(type==='pattern'){
  const coverOptions=extra.covers.map(c=>({value:c.id,label:`${c.name} - سایز ${c.size}`}));
  const clientOptions=[{value:'',label:'فعلاً انتخاب نمی‌کنم'},...extra.clients.map(c=>({value:c.id,label:c.name+(c.phone?' - '+c.phone:'')}))];
  html=selectField('کاور','coverId',coverOptions,obj?.coverId||extra.covers[0]?.id||'');
  html+=field('نام الگو','name',obj?.name)+selectField('دسته لباس','category',cats,obj?.category||cats[0])+field('متد رسم / متد دلخواه','method',obj?.methodDetail||obj?.method||'')+selectField('این الگو برای کدام مشتری استفاده شده؟','usedForClientId',clientOptions,'')+`<small class="muted">اختیاری؛ با انتخاب مشتری، یک سابقه استفاده از این الگو برای او ثبت می‌شود.</small>`+area('توضیحات الگو','description',obj?.description)+`<div class="field media-picker-field"><label>عکس الگوی کاغذی از گالری یا فایل گوشی</label><input name="photo" type="file" accept="image/*"><small class="muted">در صورت انتخاب عکس جدید، عکس قبلی جایگزین می‌شود.</small></div>`;
 }
 if(type==='usage'){
  const clients=Array.isArray(extra.clients)?extra.clients:[];
  const clientOptions=clients.map(c=>({value:c.id,label:(c.name||'مشتری بدون نام')+(c.phone?' - '+c.phone:'')}));
  html=`<div class="field usage-client-field"><label for="usageClientSelect">نام مشتری <span class="required-mark">*</span></label><select id="usageClientSelect" name="clientId" required><option value="">انتخاب نام مشتری</option>${clientOptions.map(o=>`<option value="${esc(o.value)}">${esc(o.label)}</option>`).join('')}</select><small class="muted">ابتدا نام مشتری را انتخاب کن. این سابقه به همین مشتری وصل می‌شود.</small></div>`+
  field('تاریخ پرو (شمسی)','date',jalaliToday(),'text','placeholder="مثلاً ۱۴۰۵/۰۹/۱۹" inputmode="numeric"')+
  selectField('مرحله پرو','stage',['پرو اول','پرو دوم','پرو نهایی','اصلاح بعد از تحویل'], 'پرو اول')+
  selectField('نتیجه الگو','rating',['عالی','اصلاح جزئی','اصلاح اساسی'],'عالی')+
  area('اصلاحات و نکات پرو','corrections')+
  `<div class="field media-picker-field"><label>عکس لباس از گالری گوشی (امکان انتخاب چند عکس)</label><input name="photos" type="file" accept="image/*" multiple><small class="muted">با زدن دکمه انتخاب فایل، گالری یا برنامه فایل گوشی باز می‌شود.</small></div>`+
  `<div class="field media-picker-field"><label>فایل‌های ضمیمه از گوشی (اختیاری)</label><input name="attachments" type="file" accept="*/*" multiple><small class="muted">می‌توانی فایل‌های مربوط به پرو را هم انتخاب کنی.</small></div>`;
 }
 $('#modalTitle').textContent=({cover:'ثبت کاور',client:'ثبت مشتری',pattern:'ثبت الگو',usage:'ثبت سابقه پرو'})[type];
 body.innerHTML=html;$('#editor').showModal();
 if(type==='client')$('#pickDeviceContact').onclick=pickDeviceContact;
}
$('#cancelEditor').onclick=()=>$('#editor').close();
$('#newCover').onclick=()=>openEditor('cover');
$('#newClient').onclick=()=>openEditor('client');
$('#newPattern').onclick=async()=>{const [covers,clients]=await Promise.all([StoreDB.all('covers'),StoreDB.all('clients')]);if(!covers.length)return toast('ابتدا یک کاور بساز');openEditor('pattern',null,{covers,clients})};

async function pickDeviceContact(){
 try{
  const plugin=window.Capacitor?.Plugins?.Contacts;
  if(!plugin){toast('انتخاب مخاطب فقط در نسخه APK فعال است.');return}
  // پشتیبانی از شکل‌های مختلف پاسخ مجوز در نسخه‌های مختلف افزونه
  const hasReadPermission = status =>
    status === true ||
    status === 'granted' ||
    status === 'limited' ||
    status?.granted === true ||
    status?.contacts === 'granted' ||
    status?.readContacts === 'granted';

  let permission = await plugin.getPermissions();
  if(!hasReadPermission(permission)){
    permission = await plugin.requestPermissions();
  }
  if(!hasReadPermission(permission)){
    toast('دسترسی مخاطبین فعال نشد. لطفاً از تنظیمات برنامه، مجوز مخاطبین را فعال کن.');
    return;
  }
  const result=await plugin.getContacts();
  const contacts=(result?.contacts||[]).filter(c=>(c.displayName||'').trim()||c.phoneNumbers?.length);
  if(!contacts.length){toast('مخاطبی در دفترچه تلفن پیدا نشد.');return}
  const chooser=document.createElement('dialog');
  chooser.className='contact-chooser';
  chooser.innerHTML=`<div class="modal-head"><h2>انتخاب مخاطب</h2><button type="button" class="icon-btn" id="closeContactChooser">×</button></div><input id="deviceContactSearch" placeholder="جست‌وجوی نام یا شماره"><div id="deviceContactRows" class="cards"></div>`;
  document.body.appendChild(chooser);
  const rows=chooser.querySelector('#deviceContactRows');
  const search=chooser.querySelector('#deviceContactSearch');
  const draw=()=>{
    const q=search.value.trim().toLowerCase();
    const filtered=contacts.filter(c=>{
      const phones=(c.phoneNumbers||[]).map(p=>p.number||'').join(' ');
      return ((c.displayName||'')+' '+phones).toLowerCase().includes(q);
    }).slice(0,250);
    rows.innerHTML=filtered.length?filtered.map((c,i)=>{
      const phone=(c.phoneNumbers||[]).map(p=>p.number).find(Boolean)||'';
      return `<button type="button" class="item contact-option" data-index="${contacts.indexOf(c)}"><span><strong>${safeText(c.displayName||'بدون نام')}</strong><br><small class="muted">${safeText(phone)}</small></span><span>انتخاب</span></button>`;
    }).join(''):'<div class="empty">مخاطبی پیدا نشد.</div>';
    rows.querySelectorAll('[data-index]').forEach(btn=>btn.onclick=()=>{
      const c=contacts[Number(btn.dataset.index)];
      const nameInput=$('#modalBody [name="name"]');
      const phoneInput=$('#modalBody [name="phone"]');
      if(nameInput)nameInput.value=c.displayName||'';
      if(phoneInput)phoneInput.value=(c.phoneNumbers||[]).map(p=>p.number).find(Boolean)||'';
      chooser.close();chooser.remove();toast('اطلاعات مخاطب انتخاب شد');
    });
  };
  function safeText(v){return String(v??'').replace(/[&<>"']/g,ch=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[ch]))}
  search.oninput=draw;
  chooser.querySelector('#closeContactChooser').onclick=()=>{chooser.close();chooser.remove()};
  chooser.addEventListener('click',e=>{if(e.target===chooser){chooser.close();chooser.remove()}});
  draw();chooser.showModal();
 }catch(err){
  console.error(err);
  toast(err?.message?.includes('denied')?'دسترسی به مخاطبین مجاز نیست.':'خواندن مخاطبین انجام نشد.');
 }
}

async function submitEditor(e){
 e.preventDefault();const f=new FormData(e.target);const val=n=>f.get(n)||'';const now=new Date().toISOString();
 try{
  if(editorType==='cover'){await StoreDB.put('covers',{id:editing?.id||uid(),name:val('name').trim(),size:val('size').trim(),notes:val('notes').trim(),createdAt:editing?.createdAt||now,updatedAt:now})}
  if(editorType==='client'){await StoreDB.put('clients',{id:editing?.id||uid(),name:val('name').trim(),phone:val('phone').trim(),notes:val('notes').trim(),createdAt:editing?.createdAt||now})}
  if(editorType==='pattern'){
   const coverId=val('coverId');let photo=editing?.photo||null;const file=f.get('photo');if(file&&file.size)photo=file;
   const patternId=editing?.id||uid();
   const typedMethod=val('method').trim();
   await StoreDB.put('patterns',{id:patternId,coverId,name:val('name').trim(),category:val('category'),method:typedMethod,methodDetail:'',description:val('description').trim(),photo,createdAt:editing?.createdAt||now,updatedAt:now});
   const usedForClientId=val('usedForClientId');
   if(usedForClientId){
    await StoreDB.put('usages',{id:uid(),patternId,clientId:usedForClientId,date:jalaliToday(),stage:'استفاده از الگو',rating:'ثبت‌شده',corrections:'ثبت اولیه هنگام ثبت الگو',photos:[],createdAt:now});
   }
  }
  if(editorType==='usage'){
   const photos=[...f.getAll('photos')].filter(x=>x&&x.size);
   const attachments=[...f.getAll('attachments')].filter(x=>x&&x.size);
   const jalaliDate=normalizeJalaliDate(val('date'));
   if(!jalaliDate){toast('تاریخ را به شکل شمسی ۱۴۰۵/۰۹/۱۹ وارد کن.');return}
   if(!val('clientId')){toast('لطفاً نام مشتری را انتخاب کن.');return}
   await StoreDB.put('usages',{id:uid(),patternId:extraPatternId,clientId:val('clientId'),date:jalaliDate,stage:val('stage'),rating:val('rating'),corrections:val('corrections').trim(),photos,attachments,createdAt:now});
  }
  $('#editor').close();toast('اطلاعات ذخیره شد');await refresh();
 }catch(err){console.error(err);toast('ذخیره انجام نشد: '+err.message)}
}
let extraPatternId=null;
$('#editorForm').addEventListener('submit',submitEditor);
async function remove(store,id){if(!confirm('از حذف این مورد مطمئنی؟'))return;await StoreDB.del(store,id);await refresh();toast('حذف شد')}
async function editCover(id){const x=await StoreDB.get('covers',id);openEditor('cover',x)}
async function editClient(id){const x=await StoreDB.get('clients',id);openEditor('client',x)}
async function editPattern(id){const [x,covers,clients]=await Promise.all([StoreDB.get('patterns',id),StoreDB.all('covers'),StoreDB.all('clients')]);openEditor('pattern',x,{covers,clients})}
async function addUsage(id){
 const [clients,pattern]=await Promise.all([StoreDB.all('clients'),StoreDB.get('patterns',id)]);
 if(!clients.length){toast('ابتدا از بخش مشتری‌ها یک مشتری ثبت کن.');return}
 extraPatternId=id;
 openEditor('usage',null,{clients});
 $('#modalTitle').textContent='ثبت سابقه پرو: '+(pattern?.name||'الگو');
}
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
window.showHistory=async id=>{
 const [usages,clients,patterns]=await Promise.all([StoreDB.all('usages'),StoreDB.all('clients'),StoreDB.all('patterns')]);
 const pattern=patterns.find(p=>p.id===id);
 const rows=usages.filter(u=>u.patternId===id).sort((a,b)=>b.date.localeCompare(a.date));
 const dlg=document.createElement('dialog');dlg.innerHTML=`<div class="modal-head"><h2>سوابق پرو: ${esc(pattern?.name||'الگو')}</h2><button class="icon-btn" type="button">×</button></div><div class="cards">${rows.length?rows.map(u=>{const client=clients.find(c=>c.id===u.clientId);return `<article class="item"><div><strong>${esc(client?.name||'مشتری حذف‌شده')}</strong><div class="muted">${esc(client?.phone||'')} · ${esc(displayJalaliDate(u.date))} · ${esc(u.stage)} · ${esc(u.rating)}</div><p>${esc(u.corrections||'بدون توضیحات')}</p></div></article>`}).join(''):'<div class="empty">برای این الگو سابقه‌ای ثبت نشده است.</div>'}</div><div class="actions"><button type="button" class="primary">بستن</button></div>`;
 const close=()=>{dlg.close();dlg.remove()};dlg.querySelector('.icon-btn').onclick=close;dlg.querySelector('.actions button').onclick=close;document.body.appendChild(dlg);dlg.showModal();
};
window.showClientPatternHistory=async (patternId,clientId)=>{
 const [usages,clients,patterns]=await Promise.all([StoreDB.all('usages'),StoreDB.all('clients'),StoreDB.all('patterns')]);
 const client=clients.find(c=>c.id===clientId);
 const pattern=patterns.find(p=>p.id===patternId);
 const rows=usages.filter(u=>u.patternId===patternId&&u.clientId===clientId).sort((a,b)=>(b.date||'').localeCompare(a.date||''));
 const dlg=document.createElement('dialog');
 dlg.innerHTML=`<div class="modal-head"><h2>سوابق الگو برای ${esc(client?.name||'مشتری')}</h2><button class="icon-btn" type="button">×</button></div>
 <div class="muted" style="margin-bottom:12px">الگو: ${esc(pattern?.name||'الگوی حذف‌شده')} · ${rows.length} سابقه</div>
 <div class="cards">${rows.length?rows.map((u,i)=>`<article class="item"><div><strong>${esc(u.stage||'سابقه پرو')} — ${esc(displayJalaliDate(u.date))}</strong>
 <div class="muted">نتیجه: ${esc(u.rating||'ثبت نشده')}</div>
 <p><strong>تغییرات و اصلاحات انجام‌شده:</strong><br>${esc(u.corrections||'برای این پرو اصلاحی ثبت نشده است.')}</p>
 ${u.photos?.length?`<div class="muted">عکس‌های لباس: ${u.photos.length} تصویر ثبت شده</div>`:''}
 ${u.attachments?.length?`<div class="muted">فایل‌های ضمیمه: ${u.attachments.length} فایل</div>`:''}
 </div></article>`).join(''):'<div class="empty">برای این مشتری هنوز سابقه‌ای ثبت نشده است.</div>'}</div>
 <div class="actions"><button type="button" class="primary">بستن</button></div>`;
 const close=()=>{dlg.close();dlg.remove()};
 dlg.querySelector('.icon-btn').onclick=close;
 dlg.querySelector('.actions button').onclick=close;
 document.body.appendChild(dlg);dlg.showModal();
};
async function renderClients(){const [clients,usages]=await Promise.all([StoreDB.all('clients'),StoreDB.all('usages')]);const q=$('#clientSearch').value.toLowerCase();const list=clients.filter(c=>(c.name+' '+c.phone).toLowerCase().includes(q));$('#clientList').innerHTML=list.length?list.map(c=>`<article class="item"><div><h3>${esc(c.name)}</h3><div class="muted">${esc(c.phone||'بدون شماره')} · ${usages.filter(u=>u.clientId===c.id).length} سابقه پرو<br>${esc(c.notes||'')}</div></div><div class="item-actions"><button class="small" onclick="editClient('${c.id}')">ویرایش</button><button class="small" onclick="remove('clients','${c.id}')">حذف</button></div></article>`).join(''):'<div class="empty">مشتری‌ای ثبت نشده است.</div>'}
async function renderSearch(){
 const [ps,cs,us,clients]=await Promise.all([StoreDB.all('patterns'),StoreDB.all('covers'),StoreDB.all('usages'),StoreDB.all('clients')]);
 const q=$('#globalSearch').value.trim().toLowerCase();
 if(!q){$('#searchResults').innerHTML='';return}
 const list=ps.filter(p=>{
  const c=cs.find(x=>x.id===p.coverId);
  const terms=q.replace(/وست/g,'جلیقه');
  return [p.name,p.category,p.category==='جلیقه / وست'?'جلیقه وست':'',p.method,p.methodDetail,p.description,c?.name,c?.size].join(' ').toLowerCase().includes(terms)||((q.includes('وست')||q.includes('جلیقه'))&&p.category==='جلیقه / وست')
 });
 $('#searchResults').innerHTML=list.length?list.map(p=>{
  const c=cs.find(x=>x.id===p.coverId);
  const history=us.filter(u=>u.patternId===p.id).sort((a,b)=>(b.date||'').localeCompare(a.date||''));
  const usedClients=[...new Map(history.map(u=>[u.clientId,clients.find(cl=>cl.id===u.clientId)]).filter(([id,cl])=>id&&cl)).entries()];
  const clientsHtml=usedClients.length?usedClients.map(([clientId,cl])=>`<button type="button" class="small client-history-link" onclick="showClientPatternHistory('${p.id}','${clientId}')">${esc(cl.name)}</button>`).join(' '):'هنوز برای مشتری‌ای ثبت نشده';
  return `<article class="item"><div><h3>${esc(p.name)}</h3><div class="muted">${esc(p.category)} · سایز ${esc(c?.size||'؟')} · کاور ${esc(c?.name||'؟')} · ${esc(p.method)}<br><strong>استفاده‌شده برای (برای دیدن اصلاحات روی نام مشتری بزنید):</strong><div class="client-history-list">${clientsHtml}</div></div></div><span class="muted">${history.length} پرو</span></article>`
 }).join(''):'<div class="empty">نتیجه‌ای پیدا نشد.</div>'
}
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