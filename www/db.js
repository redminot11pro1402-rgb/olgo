/* IndexedDB layer - schema version 1 */
const StoreDB = (() => {
  const DB_NAME = 'ArziveMozoonDB';
  const DB_VERSION = 1;
  let db;
  const stores = ['covers','patterns','clients','usages'];

  function open() {
    return new Promise((resolve,reject) => {
      if (db) return resolve(db);
      const req = indexedDB.open(DB_NAME,DB_VERSION);
      req.onupgradeneeded = () => {
        const d = req.result;
        if (!d.objectStoreNames.contains('covers')) {
          const s=d.createObjectStore('covers',{keyPath:'id'}); s.createIndex('size','size'); s.createIndex('name','name');
        }
        if (!d.objectStoreNames.contains('patterns')) {
          const s=d.createObjectStore('patterns',{keyPath:'id'}); s.createIndex('coverId','coverId'); s.createIndex('category','category'); s.createIndex('name','name');
        }
        if (!d.objectStoreNames.contains('clients')) {
          const s=d.createObjectStore('clients',{keyPath:'id'}); s.createIndex('name','name'); s.createIndex('phone','phone');
        }
        if (!d.objectStoreNames.contains('usages')) {
          const s=d.createObjectStore('usages',{keyPath:'id'}); s.createIndex('patternId','patternId'); s.createIndex('clientId','clientId'); s.createIndex('date','date');
        }
      };
      req.onsuccess=()=>{db=req.result;db.onversionchange=()=>{db.close();db=null};resolve(db)};
      req.onerror=()=>reject(req.error);
    });
  }
  async function all(store){const d=await open();return new Promise((res,rej)=>{const r=d.transaction(store).objectStore(store).getAll();r.onsuccess=()=>res(r.result);r.onerror=()=>rej(r.error)})}
  async function get(store,id){const d=await open();return new Promise((res,rej)=>{const r=d.transaction(store).objectStore(store).get(id);r.onsuccess=()=>res(r.result);r.onerror=()=>rej(r.error)})}
  async function put(store,value){const d=await open();return new Promise((res,rej)=>{const r=d.transaction(store,'readwrite').objectStore(store).put(value);r.onsuccess=()=>res(value);r.onerror=()=>rej(r.error)})}
  async function del(store,id){const d=await open();return new Promise((res,rej)=>{const r=d.transaction(store,'readwrite').objectStore(store).delete(id);r.onsuccess=()=>res(true);r.onerror=()=>rej(r.error)})}
  async function clearAll(){const d=await open();return new Promise((res,rej)=>{const tx=d.transaction(stores,'readwrite');stores.forEach(s=>tx.objectStore(s).clear());tx.oncomplete=()=>res(true);tx.onerror=()=>rej(tx.error)})}
  function blobToDataURL(blob){return new Promise((resolve,reject)=>{const r=new FileReader();r.onload=()=>resolve({_blobDataURL:r.result});r.onerror=()=>reject(r.error);r.readAsDataURL(blob)})}
  async function encodeValue(value){
    if(value instanceof Blob)return {...await blobToDataURL(value),_blobType:value.type||'application/octet-stream'};
    if(Array.isArray(value))return Promise.all(value.map(encodeValue));
    if(value&&typeof value==='object'){const out={};for(const [k,v] of Object.entries(value))out[k]=await encodeValue(v);return out}
    return value;
  }
  async function decodeValue(value){
    if(Array.isArray(value))return Promise.all(value.map(decodeValue));
    if(value&&typeof value==='object'){
      if(typeof value._blobDataURL==='string'){const [head,b64]=value._blobDataURL.split(',');const mime=(head.match(/data:(.*?);base64/)||[])[1]||value._blobType||'application/octet-stream';const bin=atob(b64);const bytes=new Uint8Array(bin.length);for(let i=0;i<bin.length;i++)bytes[i]=bin.charCodeAt(i);return new Blob([bytes],{type:mime})}
      const out={};for(const [k,v] of Object.entries(value))out[k]=await decodeValue(v);return out;
    }
    return value;
  }
  async function exportAll(){const data={app:'ArziveMozoon',schemaVersion:1,exportedAt:new Date().toISOString(),data:{}};for(const s of stores)data.data[s]=await Promise.all((await all(s)).map(encodeValue));return data}
  async function importAll(payload){
    if(!payload||payload.app!=='ArziveMozoon'||!payload.data)throw new Error('ساختار فایل پشتیبان معتبر نیست');
    for(const s of stores)if(!Array.isArray(payload.data[s]))throw new Error('بخش '+s+' در فایل وجود ندارد');
    const decoded={};for(const s of stores)decoded[s]=await Promise.all(payload.data[s].map(decodeValue));
    await clearAll();
    const d=await open();
    return new Promise((res,rej)=>{const tx=d.transaction(stores,'readwrite');stores.forEach(s=>decoded[s].forEach(v=>tx.objectStore(s).put(v)));tx.oncomplete=()=>res(true);tx.onerror=()=>rej(tx.error)});
  }
  return {open,all,get,put,del,exportAll,importAll,stores};
})();