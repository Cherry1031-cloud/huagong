import { open } from './cdp.mjs';
const c = await open();
const out = await c.eval(`(()=>{
  function walk(doc, depth){
    let s=[];
    for(const f of doc.querySelectorAll('iframe')){
      s.push('  '.repeat(depth)+'IFRAME '+f.id+' '+f.src);
      try{ if(f.contentDocument) s.push(...walk(f.contentDocument, depth+1)); }catch(e){ s.push('   X '+e.message); }
    }
    return s;
  }
  return [document.body.innerText.slice(0,200)].concat(walk(document,0)).join('|');
})()`);
console.log(out);
c.close();
