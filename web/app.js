const icons = {
  grid:'<rect x="3" y="3" width="7" height="7" rx="2"/><rect x="14" y="3" width="7" height="7" rx="2"/><rect x="3" y="14" width="7" height="7" rx="2"/><rect x="14" y="14" width="7" height="7" rx="2"/>',
  send:'<path d="m3 10 18-7-7 18-3-8-8-3Z"/><path d="m11 13 10-10"/>',
  history:'<path d="M3 12a9 9 0 1 0 3-7L3 8"/><path d="M3 3v5h5M12 7v5l3 2"/>',
  people:'<circle cx="9" cy="8" r="3"/><path d="M3 20v-2a6 6 0 0 1 12 0v2M16 5a3 3 0 0 1 0 6m2 3a5 5 0 0 1 3 5"/>',
  wallet:'<rect x="3" y="5" width="18" height="15" rx="3"/><path d="M3 8V6a3 3 0 0 1 3-3h12M21 11h-6a3 3 0 0 0 0 6h6"/><path d="M16 14h.1"/>',
  bell:'<path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M9 20a3 3 0 0 0 6 0"/>',
  arrow:'<path d="M5 12h14m-6-6 6 6-6 6"/>',
  receive:'<path d="M12 3v13m-5-5 5 5 5-5M4 16v4h16v-4"/>',
  chart:'<path d="M4 20V4m0 16h16M8 15v-4m5 4V7m5 8V4"/>',
  flask:'<path d="M9 3h6m-5 0v7L4 19a1 1 0 0 0 1 2h14a1 1 0 0 0 1-2l-6-9V3M7 15h10"/>',
  close:'<path d="m6 6 12 12M18 6 6 18"/>',
  repeat:'<path d="M4 9a8 8 0 0 1 14-3l2 3m0-5v5h-5M20 15a8 8 0 0 1-14 3l-2-3m0 5v-5h5"/>'
};
const icon = n => '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true">' + icons[n] + '</svg>';
const pages = [['Overview','grid'],['Payments','send'],['Activity','history'],['Directory','people'],['Demo lab','flask']];
let state = {wallets:[],transactions:[],notices:[]}, page = 'Overview', filter = 'All';
const $ = id => document.getElementById(id);
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const rupees = n => '₹' + (n / 100).toLocaleString('en-IN',{minimumFractionDigits:2,maximumFractionDigits:2});
const initials = name => name.split(' ').map(x=>x[0]).slice(0,2).join('').toUpperCase();
const person = vpa => state.wallets.find(w=>w.vpa===vpa) || {name:vpa,vpa};
const avatar = w => '<div class="avatar ' + (w.vpa.split('@')[0]) + '">' + esc(initials(w.name)) + '</div>';
const date = t => new Date(t).toLocaleString('en-IN',{day:'numeric',month:'short',year:'numeric',hour:'2-digit',minute:'2-digit'});
const btn = (label, action, glyph, cls='primary') => '<button class="btn '+cls+'" data-action="'+action+'">'+icon(glyph)+label+'</button>';
async function api(path, data) {
  const res = await fetch(path, data ? {method:'POST',body:new URLSearchParams(data)} : {});
  const result = await res.json();
  if (!res.ok) throw new Error(result.error || 'Request failed');
  return result;
}
function toast(msg) {
  $('toast').textContent=msg; $('toast').style.display='block';
  clearTimeout(toast.timer); toast.timer=setTimeout(()=>$('toast').style.display='none',3000);
}
function go(p) { page=p; filter='All'; render(); }
function heading(k,title,desc,action='') {
  return '<div class="heading"><div><div class="eyebrow">'+k+'</div><h1>'+title+'</h1><p class="sub">'+desc+'</p></div>'+action+'</div>';
}
function contacts() {
  return '<div class="contacts">'+state.wallets.filter(w=>w.vpa!=='alex@orbit').map(w=>
    '<button class="contact" data-pay="'+esc(w.vpa)+'">'+avatar(w)+'<div><strong>'+esc(w.name)+'</strong><small>'+esc(w.vpa)+'</small></div></button>').join('')+'</div>';
}
function rows(items, controls=false) {
  if (!items.length) return '<div class="empty">No transactions to show yet.</div>';
  return '<div class="table-wrap"><table><thead><tr><th>Recipient</th><th>Date & time</th><th>Amount</th><th>Status</th>'+(controls?'<th>Action</th>':'')+'</tr></thead><tbody>'+
    items.map(t=>{
      const w=person(t.to);
      return '<tr><td><button class="receipt-link person" data-receipt="'+esc(t.id)+'">'+avatar(w)+'<span><strong>'+esc(w.name)+'</strong><small>'+esc(t.note || t.type)+'</small></span></button></td><td class="sub">'+esc(date(t.time))+'</td><td class="amount">'+(t.type==='REVERSAL'?'+':'−')+rupees(t.amount)+'</td><td><span class="status '+t.status.toLowerCase()+'">'+esc(t.status)+'</span></td>'+
      (controls?'<td>'+(t.status==='PENDING'?'<button class="text-btn" data-resolve="'+esc(t.id)+'">Retry</button>':t.status==='COMPLETED' && t.type==='TRANSFER'?'<button class="text-btn" data-reverse="'+esc(t.id)+'">Reverse</button>':'—')+'</td>':'')+'</tr>';
    }).join('')+'</tbody></table></div>';
}
function overview() {
  const balance=state.wallets[0]?.balance || 0;
  return heading('PERSONAL WORKSPACE','Wallet overview','Your money, payments and recent activity in one place.')+
    '<div class="grid-top"><section class="balance-card"><div class="card-top"><span>Available wallet balance</span>'+icon('wallet')+'</div><div class="balance">'+rupees(balance)+'</div><div class="card-caption">Alex Morgan · alex@orbit</div><div class="card-actions">'+btn('Send money','send','send','light')+btn('View activity','activity','history','ghost')+'</div></section>'+
    '<section class="panel"><div class="panel-head"><h2>Quick actions</h2></div><div class="quick">'+
    [['Send money','send','send'],['Directory','directory','people'],['Activity','activity','history'],['Demo lab','lab','flask']].map(a=>'<button data-action="'+a[1]+'"><span class="quick-icon">'+icon(a[2])+'</span>'+a[0]+'</button>').join('')+'</div></section></div>'+
    '<section class="section"><div class="section-title"><h2>Frequent contacts</h2><button class="text-btn" data-action="directory">View directory '+icon('arrow')+'</button></div>'+contacts()+'</section>'+
    '<section class="section panel"><div class="panel-head"><h2>Recent activity</h2><button class="text-btn" data-action="activity">View all '+icon('arrow')+'</button></div>'+rows(state.transactions.slice(0,5))+'</section>';
}
function render() {
  $('nav').innerHTML=pages.map(([p,i])=>'<button class="nav-item '+(page===p?'active':'')+'" data-page="'+p+'">'+icon(i)+p+'</button>').join('');
  $('crumb').textContent=page;
  if(page==='Overview') $('content').innerHTML=overview();
  if(page==='Payments') $('content').innerHTML=heading('PAYMENT WORKSPACE','Send a payment','Transfer demo funds to a registered UPI-style address.',btn('New payment','send','send'))+
    '<section class="panel"><div class="panel-head"><h2>Choose a recipient</h2></div>'+contacts()+'</section><section class="section panel"><h2>Payment history</h2>'+rows(state.transactions,true)+'</section>';
  if(page==='Directory') $('content').innerHTML=heading('RECIPIENTS','Payment directory','Select a demo contact to start a transfer.')+'<section class="panel">'+contacts()+'</section>';
  if(page==='Activity') {
    const items=state.transactions.filter(t=>filter==='All'||t.status===filter.toUpperCase());
    $('content').innerHTML=heading('TRANSACTION LEDGER','Activity','Review payment status and compensation records.')+
      '<section class="panel"><div class="panel-head"><h2>Transactions</h2><select id="filter" class="filter">'+['All','Completed','Pending','Reversed'].map(s=>'<option '+(filter===s?'selected':'')+'>'+s+'</option>').join('')+'</select></div>'+rows(items,true)+'</section>';
    $('filter').onchange=e=>{filter=e.target.value;render();};
  }
  if(page==='Demo lab') $('content').innerHTML=heading('SIMULATION WORKSPACE','Demo lab','Exercise recovery and compensation using simulated payments.')+
    '<section class="panel"><div class="panel-head"><h2>Recovery scenarios</h2></div><p class="sub">Create a payment with a simulated timeout. It stays pending until retried. Reverse a completed transfer to create a compensating ledger entry.</p><div class="card-actions">'+btn('Simulate timeout','timeout','flask')+btn('Open activity','activity','history','outline')+'</div></section>'+
    '<section class="section panel"><h2>Scenario transactions</h2>'+rows(state.transactions,true)+'</section>';
}
function modal(title, body) {
  $('modalBody').innerHTML='<div class="modal-head"><h2>'+title+'</h2><button class="icon-btn" data-action="close" aria-label="Close">'+icon('close')+'</button></div>'+body;
  if(!$('modal').open) $('modal').showModal();
}
function payModal(to='', timeout=false) {
  modal('Send money','<p class="sub">Demo wallet balance · '+rupees(state.wallets[0].balance)+'</p><form id="payForm">'+
    '<label class="field">Recipient<select name="to" required><option value="">Select a contact</option>'+state.wallets.filter(w=>w.vpa!=='alex@orbit').map(w=>'<option value="'+esc(w.vpa)+'" '+(to===w.vpa?'selected':'')+'>'+esc(w.name+' · '+w.vpa)+'</option>').join('')+'</select></label>'+
    '<label class="field">Amount (₹)<input name="amount" type="number" min="0.01" step="0.01" placeholder="0.00" required></label>'+
    '<label class="field">Payment note<input name="note" maxlength="80" placeholder="What is this for?"></label>'+
    '<label class="check"><input type="checkbox" name="timeout" '+(timeout?'checked':'')+'> Simulate bank timeout</label><div class="error" id="formError"></div><button class="btn primary full" type="submit">Confirm payment '+icon('arrow')+'</button></form>');
  const key=globalThis.crypto?.randomUUID?.() || String(Date.now())+'-'+Math.random();
  $('payForm').onsubmit=async e=>{
    e.preventDefault(); const form=new FormData(e.target); const submit=e.target.querySelector('button[type=submit]'); submit.disabled=true;
    try {
      state=await api('/api/pay',{key,to:form.get('to'),amount:form.get('amount'),note:form.get('note'),timeout:form.has('timeout')});
      $('modal').close(); render(); toast(form.has('timeout')?'Payment marked pending':'Payment completed');
    } catch(err) { $('formError').textContent=err.message; submit.disabled=false; }
  };
}
async function resolve(id,reverse) {
  try { state=await api('/api/resolve',{id,reverse}); render(); toast(reverse?'Compensation recorded':'Payment completed'); }
  catch(err){toast(err.message);}
}
document.addEventListener('click',e=>{
  const b=e.target.closest('button'); if(!b)return;
  if(b.dataset.page) go(b.dataset.page);
  if(b.dataset.pay) payModal(b.dataset.pay);
  if(b.dataset.receipt) {
    const t=state.transactions.find(x=>x.id===b.dataset.receipt);
    if(t) modal('Payment receipt','<div class="receipt-amount">'+rupees(t.amount)+'</div><p class="sub">'+esc(t.status)+' · '+esc(t.type)+'</p><div class="receipt-details">'+
      [['From',t.from],['To',t.to],['Date',date(t.time)],['Reference',t.id],['Note',t.note||'—']].map(([k,v])=>'<div><small>'+esc(k)+'</small><strong>'+esc(v)+'</strong></div>').join('')+'</div>');
  }
  if(b.dataset.resolve) resolve(b.dataset.resolve,false);
  if(b.dataset.reverse) modal('Reverse payment','<p class="sub">This will create a compensating transfer and retain the original record.</p><button class="btn primary full" id="confirmReverse">Confirm reversal</button>') , $('confirmReverse').onclick=()=>{$('modal').close();resolve(b.dataset.reverse,true);};
  switch(b.dataset.action) {
    case 'send':payModal();break;
    case 'timeout':payModal('',true);break;
    case 'activity':go('Activity');break;
    case 'directory':go('Directory');break;
    case 'lab':go('Demo lab');break;
    case 'close':$('modal').close();break;
  }
});
$('bell').innerHTML=icon('bell');
$('bell').onclick=()=>modal('Notifications',state.notices.length?state.notices.map(n=>'<div class="notice"><strong>'+esc(n.title)+'</strong><small>'+esc(n.detail)+' · '+esc(date(n.time))+'</small></div>').join(''):'<p class="sub">No notifications yet.</p>');
api('/api/state').then(s=>{state=s;render();}).catch(err=>{$('content').innerHTML='<p class="error">'+esc(err.message)+'</p>';});
