import { createCommerce } from "./commerce.js";
/* HueBid HUSC-09 / SRS v2.0 UI foundation. No external libraries, no fake auction/payment. */
const ROOT = '/api/v1';
const app = document.getElementById('app');
const toastNode = document.getElementById('toast');
const HUEBID_AUTH_KEY = 'huebid-shared-auth-v2';
const HUEBID_REMEMBER_KEY = 'huebid-remembered-auth-v1';
const rememberedAuth = (() => {
  try {
    const saved = JSON.parse(localStorage.getItem(HUEBID_REMEMBER_KEY) || 'null');
    if (!saved?.token || !Number.isFinite(Number(saved.expiresAt)) || Number(saved.expiresAt) <= Date.now()) {
      localStorage.removeItem(HUEBID_REMEMBER_KEY);
      return null;
    }
    return saved;
  } catch {
    try { localStorage.removeItem(HUEBID_REMEMBER_KEY); } catch {}
    return null;
  }
})();
const restoredAuth = rememberedAuth || (() => {
  try { return JSON.parse(sessionStorage.getItem(HUEBID_AUTH_KEY) || 'null'); }
  catch { return null; }
})();
const session = {
  token: restoredAuth?.token || null,
  userId: restoredAuth?.userId || null,
  roles: Array.isArray(restoredAuth?.roles) ? restoredAuth.roles : [],
  email: restoredAuth?.email || null,
  remember: Boolean(rememberedAuth),
  expiresAt: rememberedAuth ? Number(rememberedAuth.expiresAt) : null
};
function saveSharedAuth() {
  const removeSavedAuth = () => {
    try { sessionStorage.removeItem(HUEBID_AUTH_KEY); } catch {}
    try { localStorage.removeItem(HUEBID_REMEMBER_KEY); } catch {}
  };
  if (!session.token) {
    removeSavedAuth();
    return;
  }
  const payload = {token:session.token,userId:session.userId,roles:session.roles,email:session.email};
  try {
    if (session.remember) {
      const expiresAt = Number(session.expiresAt) || Date.now() + 7 * 24 * 60 * 60 * 1000;
      localStorage.setItem(HUEBID_REMEMBER_KEY, JSON.stringify({...payload,expiresAt}));
      sessionStorage.removeItem(HUEBID_AUTH_KEY);
    } else {
      sessionStorage.setItem(HUEBID_AUTH_KEY, JSON.stringify(payload));
      localStorage.removeItem(HUEBID_REMEMBER_KEY);
    }
  } catch {
    // If browser storage is restricted, fall back to tab-only persistence.
    try { sessionStorage.setItem(HUEBID_AUTH_KEY, JSON.stringify(payload)); } catch {}
  }
}
const notificationState = {token:null,timer:null,loading:false,firstLoaded:false,lastUnread:0};
const ui = { page: 0, size: 12 };
let activeCommerce = null;
let renderCycle = 0;
const currency = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 });
const e = value => String(value ?? '').replace(/[&<>"']/g, ch => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[ch]));
const money = value => value == null ? 'Liên hệ' : currency.format(Number(value));
const formatDate = value => value ? new Date(value).toLocaleString('vi-VN') : '—';
// SQL Server DATETIME2 stores UTC without an offset; notifications must parse as UTC.
const formatNotificationDate = value => {
  if(!value)return '—';
  const text=String(value);
  const normalized=/[zZ]|[+-]\d\d:\d\d$/.test(text)?text:text+'Z';
  const ms=Date.parse(normalized);
  return Number.isFinite(ms)?new Date(ms).toLocaleString('vi-VN'):'—';
};
const dataOf = obj => obj && Object.prototype.hasOwnProperty.call(obj, 'data') ? obj.data : obj && obj.success === true ? null : obj;
const STATUS_LABELS = {
  ACTIVE:'Đang hoạt động', INACTIVE:'Ngừng hoạt động',
  PENDING_EKYC:'Chờ xác minh danh tính', UNVERIFIED:'Chưa xác minh', LOCKED:'Đã khóa',
  DRAFT:'Bản nháp', PENDING_REVIEW:'Chờ kiểm duyệt', APPROVED:'Đã phê duyệt',
  REJECTED:'Bị từ chối', EKYC_REVIEWING:'Đang chờ duyệt', EKYC_PENDING:'Chờ xác minh',
  UPCOMING:'Sắp diễn ra', ONGOING:'Đang diễn ra', PAUSED:'Đang tạm dừng',
  ENDED:'Đã kết thúc', CANCELED:'Đã hủy', CANCELLED:'Đã hủy',
  PENDING:'Đang chờ xử lý', SUCCESS:'Thành công', FAILED:'Thất bại',
  EXPIRED:'Đã hết hạn', REVIEW:'Chờ đối soát', PAID:'Đã thanh toán',
  UNPAID:'Chưa thanh toán', CONFIRMED:'Đã xác nhận', PROCESSING:'Đang xử lý',
  SHIPPED:'Đang vận chuyển', DELIVERED:'Đã giao hàng', COMPLETED:'Hoàn tất',
  OPEN:'Đang mở', CLOSED:'Đã đóng', ACTIVE_BID:'Đang tham gia',
  REVOKED:'Đã thu hồi', VERIFIED:'Đã xác minh', RELEASED:'Đã hoàn trả',
  FORFEITED:'Đã tịch thu tiền cọc', APPLIED_TO_ORDER:'Đã chuyển vào thanh toán đơn hàng',
  ELIGIBLE:'Đủ điều kiện', INELIGIBLE:'Chưa đủ điều kiện', EXHAUSTED:'Đã dùng hết hạn mức',
  REFUNDED:'Đã hoàn tiền', DISPUTED:'Đang tranh chấp', RESOLVED:'Đã xử lý'
};
const statusLabel = value => {
  const key = String(value ?? '').trim().toUpperCase();
  return STATUS_LABELS[key] || (key ? key.replaceAll('_',' ').toLocaleLowerCase('vi') : '—');
};
const ROLE_LABELS = {
  ADMIN:'Quản trị viên',
  BIDDER:'Người tham gia đấu giá',
  SELLER:'Người bán'
};
function displayRoles(roles) {
  const set = new Set((Array.isArray(roles) ? roles : []).map(x => String(x).toUpperCase()));
  if (set.has('ADMIN')) return ROLE_LABELS.ADMIN;
  const labels = ['BIDDER','SELLER'].filter(role => set.has(role)).map(role => ROLE_LABELS[role]);
  return labels.join(', ') || 'Chưa xác thực';
}
const state = v => `<span class="pill">${e(statusLabel(v))}</span>`;

async function api(path, {method='GET', body, auth=false, multipart=false}={}) {
  const headers = {Accept:'application/json'};
  if(auth) {
    if(!session.token) throw new Error('Hãy đăng nhập trước khi sử dụng chức năng này.');
    headers.Authorization = `Bearer ${session.token}`;
  }
  if(body && !multipart) headers['Content-Type']='application/json';
  let response;
  try {
    response = await fetch(ROOT + path, {method, headers, body: body ? (multipart ? body : JSON.stringify(body)) : undefined, cache:'no-store'});
  } catch {
    throw new Error('Không thể kết nối Backend HueBid. Kiểm tra Spring Boot cổng 8080.');
  }
  const raw = await response.text();
  let value;
  try { value=raw ? JSON.parse(raw) : {}; } catch { value={message:raw.slice(0,160)}; }
  if(!response.ok || value.success === false) {
    const detail = value.data && typeof value.data === 'object' && !Array.isArray(value.data)
      ? Object.entries(value.data).map(([key, message]) => `${key}: ${message}`).join('; ')
      : '';
    const info = detail || value.message || `HTTP ${response.status}`;
    if(response.status === 401 && auth) {session.token=null;session.userId=null;session.roles=[];session.email=null;session.remember=false;session.expiresAt=null;saveSharedAuth();authLabel();throw new Error(`${info}. JWT có thể đã hết hạn; hãy đăng nhập lại.`);}
    throw new Error(info);
  }
  return dataOf(value);
}
function notify(message,error=false) {
  toastNode.textContent=message; toastNode.className=`toast visible${error?' error':''}`;
  clearTimeout(notify.timeout);
  notify.timeout=setTimeout(()=>toastNode.className='toast',4800);
}
function setLoading(){app.innerHTML='<div class="loading">Đang tải dữ liệu HueBid…</div>';}
function authLabel() {
  document.getElementById('account-label').textContent = session.token
    ? `${session.email || 'Tài khoản'} · ${displayRoles(session.roles)}`
    : 'Chưa đăng nhập';
  document.getElementById('auth-button').textContent=session.token ? 'Đăng xuất' : 'Đăng nhập';
  document.getElementById('guest-login').hidden=Boolean(session.token);
  // Chỉ tài khoản có vai trò ADMIN mới nhìn thấy mục Quản trị trên thanh điều hướng.
  const adminNav=document.querySelectorAll('[data-admin-only]');
  const isAdmin=Boolean(session.token)&&session.roles.some(role=>String(role).toUpperCase()==='ADMIN');
  adminNav.forEach(node=>node.hidden=!isAdmin);
  document.getElementById('account-avatar').textContent=session.token
    ? (session.email||'HB').slice(0,2).toUpperCase() : 'HB';
  startNotificationBell();
}
/** Shared header notification bell: polls only while signed in, no full-page refresh. */
function safeNotificationRoute(route){
  const value=String(route||'');
  return /^#\/(?:orders(?:\/\d+)?|auctions(?:\/\d+)?|seller\/reviews|admin(?:\/.*)?|wallet|notifications)$/.test(value)
    ? value:'#/notifications';
}
function closeNotificationBell(){
  const panel=document.getElementById('hb-notification-panel');
  const button=document.getElementById('hb-notification-trigger');
  if(panel)panel.hidden=true;
  if(button)button.setAttribute('aria-expanded','false');
}
function startNotificationBell(){
  const anchor=document.getElementById('hb-notification-anchor');
  if(!anchor)return;
  const token=session.token||null;
  anchor.hidden=!token;
  if(notificationState.token===token && notificationState.timer)return;
  clearInterval(notificationState.timer);
  notificationState.timer=null;
  notificationState.token=token;
  notificationState.firstLoaded=false;
  notificationState.lastUnread=0;
  notificationState.loading=false;
  if(!token){
    closeNotificationBell();
    const count=document.getElementById('hb-notification-count');
    if(count){count.hidden=true;count.textContent='0';}
    return;
  }
  void loadNotificationBell();
  notificationState.timer=setInterval(()=>{
    if(document.visibilityState!=='hidden')void loadNotificationBell();
  },5000);
}
async function loadNotificationBell(){
  const token=notificationState.token;
  if(!token||!session.token||notificationState.loading)return;
  notificationState.loading=true;
  try{
    const inbox=await api('/notifications?size=6',{auth:true});
    if(session.token!==token||notificationState.token!==token)return;
    const unread=Math.max(0,Number(inbox.unreadCount)||0);
    const count=document.getElementById('hb-notification-count');
    if(count){count.textContent=unread>99?'99+':String(unread);count.hidden=unread===0;}
    const content=document.getElementById('hb-notification-content');
    if(content){
      const rows=Array.isArray(inbox.content)?inbox.content:[];
      content.innerHTML=rows.length?rows.map(n=>`<button class="hb-notification-item ${n.DaDoc?'':'unread'}" type="button" data-bell-id="${Number(n.MaThongBao)}" data-bell-link="${e(safeNotificationRoute(n.DuongDanLienKet))}">
         <strong>${e(n.TieuDe)}</strong><span>${e(n.NoiDung)}</span>
         <small>${e(formatNotificationDate(n.TaoLuc))}${n.DaDoc?'':' · Chưa đọc'}</small>
       </button>`).join(''):'<div class="hb-notification-empty">Bạn chưa có thông báo.</div>';
    }
    if(notificationState.firstLoaded&&unread>notificationState.lastUnread)
      notify(`Bạn có ${unread-notificationState.lastUnread} thông báo mới.`);
    notificationState.firstLoaded=true;
    notificationState.lastUnread=unread;
  }catch(err){
    const content=document.getElementById('hb-notification-content');
    if(content && !content.children.length)content.textContent='Chưa thể tải thông báo.';
  }finally{notificationState.loading=false;}
}
const bellTrigger=document.getElementById('hb-notification-trigger');
bellTrigger?.addEventListener('click',()=>{
  const panel=document.getElementById('hb-notification-panel');
  if(!panel)return;
  panel.hidden=!panel.hidden;
  bellTrigger.setAttribute('aria-expanded',String(!panel.hidden));
  if(!panel.hidden)void loadNotificationBell();
});
document.getElementById('hb-notification-content')?.addEventListener('click',async event=>{
  const button=event.target.closest('[data-bell-id]');
  if(!button)return;
  const to=safeNotificationRoute(button.dataset.bellLink);
  const id=Number(button.dataset.bellId);
  if(Number.isSafeInteger(id)&&id>0){
    try{await api(`/notifications/${id}/read`,{method:'PUT',auth:true});}catch{}
  }
  closeNotificationBell();
  await loadNotificationBell();
  location.hash=to;
  if(location.hash===to&&to==='#/notifications')render();
});
document.getElementById('hb-notification-all-read')?.addEventListener('click',async()=>{
  try{await api('/notifications/read-all',{method:'PUT',auth:true});await loadNotificationBell();}
  catch(err){notify(err.message,true);}
});
document.getElementById('hb-notification-view-all')?.addEventListener('click',closeNotificationBell);
document.addEventListener('click',event=>{
  const account=document.querySelector('.account-menu');if(account&&!account.contains(event.target))account.removeAttribute('open');
  const anchor=document.getElementById('hb-notification-anchor');
  if(anchor&&!anchor.contains(event.target))closeNotificationBell();
});
document.addEventListener('keydown',event=>{if(event.key==='Escape'){closeNotificationBell();document.querySelector('.account-menu')?.removeAttribute('open');}});
document.addEventListener('visibilitychange',()=>{if(document.visibilityState==='visible')void loadNotificationBell();});

const navIcons={
  home:'<path d="m3 10 9-7 9 7v10H3z"/>', user:'<circle cx="12" cy="8" r="4"/><path d="M4 21v-2a8 8 0 0 1 16 0v2"/>',
  shield:'<path d="M12 3 4 6v6c0 5 8 9 8 9s8-4 8-9V6z"/><path d="m9 12 2 2 4-4"/>',
  box:'<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M8 4v5h8V4"/>',
  gavel:'<path d="m13 5 6 6-4 4-6-6zm-3 7-7 7m9 2h10"/>',
  wallet:'<rect x="3" y="5" width="18" height="14" rx="3"/><path d="M15 10h6v4h-6a2 2 0 0 1 0-4"/>',
  order:'<rect x="5" y="4" width="14" height="17" rx="2"/><path d="M9 9h6m-6 4h6m-6 4h4"/>',
  chart:'<path d="M4 4v16h16M8 16v-4m4 4V7m4 9v-6"/>',
  alert:'<circle cx="12" cy="12" r="9"/><path d="M12 7v5m0 4h.01"/>',
  bell:'<path d="M18 8a6 6 0 0 0-12 0v4c0 3-3 5-3 5h18s-3-2-3-5V8M10 21h4"/>',
  plus:'<rect x="4" y="4" width="16" height="16" rx="3"/><path d="M12 8v8M8 12h8"/>'
};
const navigationIcon=name=>'<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">'+(navIcons[name]||navIcons.box)+'</svg>';
function updateShell(path){
  const layout=document.getElementById('page-layout'), side=document.getElementById('section-nav');
  const isAdmin=path==='/admin'||path.startsWith('/admin/');
  const allowedAdmin=Boolean(session.token)&&session.roles.includes('ADMIN');
  const sideGroups=isAdmin&&allowedAdmin?[
    ['Tổng quan',[['/admin','Tổng quan','home']]],
    ['Vận hành',[['/admin/accounts','Tài khoản','user'],['/admin/ekyc','Duyệt eKYC','shield'],['/admin/reviews','Kiểm duyệt tài sản','box'],['/admin/auctions','Điều hành phiên','gavel'],['/admin/orders','Đơn hàng','order'],['/admin/disputes','Tranh chấp','alert']]],
    ['Tài chính',[['/admin/finance','Ví & giao dịch','wallet'],['/admin/statistics','Thống kê','chart']]]
  ]:(session.token&&/^\/(account|ekyc|seller|orders|notifications)(\/|$)/.test(path)?[
    ['Tài khoản',[['/account','Hồ sơ cá nhân','user'],['/ekyc','Xác minh danh tính','shield'],['/seller','Tài sản của tôi','box'],['/seller/new','Đăng bán tài sản','plus'],['/seller/reviews','Yêu cầu kiểm duyệt','order'],['/wallet','Ví & thanh toán','wallet'],['/orders','Đơn hàng','order'],['/notifications','Thông báo','bell']]]
  ]:[]);
  side.hidden=!sideGroups.length;
  layout.classList.toggle('with-sidebar',Boolean(sideGroups.length));
  document.body.classList.toggle('admin-mode',isAdmin&&allowedAdmin);
  document.body.dataset.page=path.split('/')[1]||'home';
  side.innerHTML=sideGroups.map(([title,links])=>'<div class="section-nav-group">'+(isAdmin?'<span class="section-nav-title">'+title+'</span>':'')+links.map(([route,label,ico])=>'<a data-nav="'+route+'" href="#'+route+'">'+navigationIcon(ico)+label+'</a>').join('')+'</div>').join('');
  document.querySelector('.account-menu')?.removeAttribute('open');
}
function setActive(path){
  const normalized=path.startsWith('/admin/review/')?'/admin/reviews':path;
  document.querySelectorAll('.main-nav,.mobile-nav,.section-nav,.account-popover').forEach(group=>{
    const links=[...group.querySelectorAll('[data-nav]')];
    const active=links.filter(link=>{
      const route=link.dataset.nav;
      return route==='/'||route==='/admin'?normalized===route:normalized===route||normalized.startsWith(route+'/');
    }).sort((a,b)=>b.dataset.nav.length-a.dataset.nav.length)[0];
    links.forEach(link=>{
      link.classList.toggle('active',link===active);
      if(link===active)link.setAttribute('aria-current','page');else link.removeAttribute('aria-current');
    });
  });
}
const empty = (title, subtitle='') => `<div class="empty"><strong>${e(title)}</strong><span>${e(subtitle)}</span></div>`;
const header = (eyebrow,title,description='') => `<div class="page-head"><span class="eyebrow">${e(eyebrow)}</span><h1>${e(title)}</h1>${description?`<p>${e(description)}</p>`:''}</div>`;
const field = (name, label, type='text', required=false, value='', attrs='') => `<div class="field"><label for="${e(name)}">${e(label)}</label><input id="${e(name)}" name="${e(name)}" type="${e(type)}" value="${e(value)}" ${required?'required':''} ${attrs}></div>`;
const val = (form,name) => String(new FormData(form).get(name) ?? '').trim();
// Passwords must be preserved exactly; do not trim before BCrypt verification.
const rawVal = (form,name) => String(new FormData(form).get(name) ?? '');
function requireRole(role){if(!session.token){location.hash='#/login';throw new Error('Hãy đăng nhập để tiếp tục.');}if(!session.roles.includes(role) && !session.roles.includes('ADMIN'))throw new Error(`Bạn cần quyền ${ROLE_LABELS[role]||role} để truy cập chức năng này.`);}

async function accountPage() {
  if(!session.token){
    app.innerHTML=header('TÀI KHOẢN','Tài khoản HueBid','Đăng nhập hoặc đăng ký để quản lý tài sản, đấu giá và đơn hàng.')+
      '<div class="panel"><div class="btn-group"><a href="#/login" class="btn">Đăng nhập</a><a href="#/register" class="btn btn-outline">Tạo tài khoản</a></div></div>';
    return;
  }
  const me=await api('/account/me',{auth:true});
  let ekyc=null;
  if(me.trangThaiTaiKhoan==='PENDING_EKYC'){
    try{ekyc=await api('/account/ekyc/me',{auth:true});}catch{}
  }
  const onboarding = me.trangThaiTaiKhoan==='PENDING_EKYC'
    ? (ekyc?.trangThai==='EKYC_REVIEWING'
        ? `<div class="notice warn"><strong>Hồ sơ xác minh danh tính đang chờ quản trị viên duyệt.</strong><br>Bạn không cần nộp lại hồ sơ. Sau khi được phê duyệt, tài khoản sẽ có quyền tham gia đấu giá và đăng bán tài sản.</div>`
        : `<div class="notice warn"><strong>Tài khoản đã đăng ký và xác minh OTP.</strong><br>Hãy hoàn thành eKYC. Sau đó tài khoản sẽ chờ quản trị viên duyệt hồ sơ.</div><a href="#/ekyc" class="btn">Tiếp tục xác minh eKYC</a>`)
    : me.trangThaiTaiKhoan==='ACTIVE'
      ? `<div class="notice">Tài khoản của bạn đã được xác thực và sẵn sàng tham gia giao dịch. Vai trò: ${e(displayRoles(me.vaiTro))}</div>`
      : '';
  const quickActions=me.trangThaiTaiKhoan==='ACTIVE'
    ? `<div class="stack"><a href="#/seller" class="btn btn-outline">Tài sản đăng bán</a><a href="#/auctions" class="btn btn-outline">Các phiên đấu giá</a><a href="#/wallet" class="btn btn-outline">Ví &amp; tiền cọc</a><a href="#/orders" class="btn btn-outline">Đơn hàng của tôi</a></div>`
    : `<div class="notice warn">Quyền tham gia đấu giá và đăng bán tài sản sẽ được mở sau khi quản trị viên phê duyệt xác minh danh tính.</div>`;
  app.innerHTML=header('TÀI KHOẢN','Hồ sơ của tôi','Quản lý thông tin và thiết lập tài khoản của bạn.')+
    `<div class="split"><section class="panel"><h2>Thông tin tài khoản</h2>
    <div class="kv"><span>Mã tài khoản</span><strong>${e(me.maNguoiDung)}</strong></div>
    <div class="kv"><span>Họ và tên</span><strong>${e(me.hoTen||'Chưa cập nhật')}</strong></div>
    <div class="kv"><span>Email</span><strong>${e(me.email)}</strong></div>
    <div class="kv"><span>Số điện thoại</span><strong>${e(me.soDienThoai||'—')}</strong></div>
    <div class="kv"><span>Địa chỉ</span><strong class="kv-multiline">${e(me.diaChiGiaoHang||'Chưa cập nhật')}</strong></div>
    <div class="kv"><span>Ngân hàng liên kết</span><strong>${e(me.tenNganHang||'Chưa liên kết')}</strong></div>
    <div class="kv"><span>Số tài khoản</span><strong>${me.soTaiKhoanNganHang?e(me.soTaiKhoanNganHang):'—'}</strong></div>
    <div class="kv"><span>Chủ tài khoản</span><strong>${e(me.tenChuTaiKhoan||'—')}</strong></div>
    <div class="kv"><span>Trạng thái</span>${state(me.trangThaiTaiKhoan)}</div>
    <div class="kv"><span>Vai trò</span><strong>${e(displayRoles(me.vaiTro))}</strong></div>${onboarding}
    <hr class="divider"><h2>Chỉnh sửa hồ sơ</h2>
    <form id="profile-edit" class="stack">
      ${field('hoTen','Họ và tên','text',!me.hoTen,me.hoTen||'','maxlength="150" autocomplete="name"')}
      ${field('soDienThoai','Số điện thoại','tel',false,me.soDienThoai||'','maxlength="10" inputmode="numeric" pattern="0[0-9]{9}" title="Nhập 10 chữ số, bắt đầu bằng 0" autocomplete="tel"')}
      <div class="field"><label for="profile-address">Địa chỉ giao nhận</label><textarea id="profile-address" name="diaChiGiaoHang" rows="3" maxlength="500" placeholder="Nhập địa chỉ giao nhận">${e(me.diaChiGiaoHang||'')}</textarea></div>
      <fieldset class="bank-profile-fields"><legend>Thông tin tài khoản ngân hàng</legend>
       
        ${field('tenNganHang','Tên ngân hàng','text',false,me.tenNganHang||'','maxlength="150" autocomplete="off" placeholder="Ví dụ: Vietcombank"')}
        ${field('soTaiKhoanNganHang','Số tài khoản ngân hàng','text',false,me.soTaiKhoanNganHang||'','maxlength="30" inputmode="numeric" pattern="[0-9]{6,30}" placeholder="6–30 chữ số"')}
        ${field('tenChuTaiKhoan','Tên chủ tài khoản','text',false,me.tenChuTaiKhoan||'','maxlength="150" autocomplete="off" placeholder="Tên chủ tài khoản"')}
      </fieldset>
      <div class="btn-group"><button id="send-phone-otp" class="btn btn-outline" type="button">Thêm / xác minh số điện thoại</button><button class="btn" type="submit">Lưu thông tin hồ sơ</button></div>
      <div id="phone-otp-area" class="stack" hidden>
        ${field('maOtp','Mã OTP xác minh số mới','text',false,'','maxlength="6" inputmode="numeric" pattern="[0-9]{6}" autocomplete="one-time-code"')}
        <button id="verify-phone-otp" class="btn btn-outline" type="button">Xác nhận số điện thoại mới</button>
      </div>
      <p class="small muted">Lưu ý: Việc thay đổi số điện thoại yêu cầu xác thực qua mã OTP gửi về số mới. Thông tin địa chỉ và tài khoản ngân hàng sẽ được cập nhật khi nhấn Lưu thông tin hồ sơ.</p>
    </form>
    </section><section class="panel"><h2>Truy cập nhanh</h2>${quickActions}
    <p class="small muted" style="margin-top:20px">Hoàn tất xác minh danh tính (eKYC) để mở khóa tính năng tham gia đấu giá và đăng bán tài sản.</p></section></div>`;

  const profileForm=app.querySelector('#profile-edit');
  const phoneInput=profileForm.elements.soDienThoai;
  const otpArea=app.querySelector('#phone-otp-area');
  let phoneOtpSentFor=null;
  app.querySelector('#send-phone-otp').addEventListener('click',async()=>{
    const phone=phoneInput.value.trim();
    if(!/^0\d{9}$/.test(phone)){notify('Số điện thoại phải gồm 10 chữ số và bắt đầu bằng 0.',true);return;}
    try{
      await api('/account/profile/phone-change/send',{method:'POST',auth:true,body:{soDienThoai:phone}});
      phoneOtpSentFor=phone;otpArea.hidden=false;
      notify('Đã yêu cầu mã xác minh SMS. Kiểm tra tin nhắn gửi tới số điện thoại đã nhập.');
    }catch(err){notify(err.message,true);}
  });
  app.querySelector('#verify-phone-otp').addEventListener('click',async()=>{
    const phone=phoneInput.value.trim();
    const code=val(profileForm,'maOtp');
    if(!phoneOtpSentFor||phoneOtpSentFor!==phone){notify('Hãy gửi OTP cho đúng số điện thoại mới trước.',true);return;}
    if(!/^\d{6}$/.test(code)){notify('OTP phải gồm đúng 6 chữ số.',true);return;}
    try{
      await api('/account/profile/phone-change/verify',{method:'POST',auth:true,body:{soDienThoai:phone,maOtp:code}});
      me.soDienThoai=phone;phoneOtpSentFor=null;otpArea.hidden=true;
      notify('Đã xác minh và cập nhật số điện thoại.');
      await accountPage();
    }catch(err){notify(err.message,true);}
  });
  profileForm.addEventListener('submit',async ev=>{
    ev.preventDefault();
    try{
      await api('/account/profile',{method:'PUT',auth:true,body:{hoTen:val(profileForm,'hoTen'),diaChiGiaoHang:String(new FormData(profileForm).get('diaChiGiaoHang')??''),
        tenNganHang:val(profileForm,'tenNganHang'),soTaiKhoanNganHang:val(profileForm,'soTaiKhoanNganHang'),
        tenChuTaiKhoan:val(profileForm,'tenChuTaiKhoan')}});
      notify('Đã lưu thông tin hồ sơ.');
      await accountPage();
    }catch(err){notify(err.message,true);}
  });
}

async function home(showHero=true) {
  app.innerHTML = `${showHero?`<section class="hero"><div class="hero-copy"><span class="eyebrow">Sàn đấu giá HueBid</span><h1>Nơi giá trị<br>được trân trọng.</h1><p>Khám phá hiện vật độc bản, biển số và tài sản sưu tầm. Tham gia phiên đấu giá minh bạch ngay hôm nay.</p><div class="btn-group"><a class="btn" href="#/auctions">Khám phá đấu giá</a><a class="btn btn-outline" href="#/seller/new">Gửi tài sản đấu giá</a></div></div><div class="hero-media"><img src="./assets/heritage.webp" alt="Đĩa sứ men lam trên giá trưng bày" fetchpriority="high"><span>Bộ sưu tập · Cổ vật và di sản</span></div></section>`:''}
  <section id="home-auction-market" class="auction-home" aria-label="Khám phá phiên đấu giá">
    <div class="auction-home-intro"><div><h2>${showHero?'Khám phá phiên đấu giá':'Các phiên đấu giá'}</h2><p>Tìm kiếm tài sản theo danh mục, mức giá và trạng thái phiên.</p></div>${showHero?'<a class="text-link" href="#/auctions">Xem tất cả phiên</a>':''}</div>
    <div class="auction-home-tabs" role="group" aria-label="Lọc theo trạng thái phiên">
      <button type="button" class="auction-home-tab active" data-home-status="ALL" aria-pressed="true">Tất cả phiên</button>
      <button type="button" class="auction-home-tab" data-home-status="ONGOING" aria-pressed="false">Đang diễn ra <span id="home-live-count" class="auction-home-counter">0</span></button>
      <button type="button" class="auction-home-tab" data-home-status="UPCOMING" aria-pressed="false">Sắp diễn ra</button>
      <button type="button" class="auction-home-tab" data-home-status="ENDED" aria-pressed="false">Đã kết thúc</button>
    </div>
    <form id="home-auction-filters" class="auction-home-filters">
      <div class="market-filter-row">
        <label class="market-search"><span class="sr-only">Tên tài sản / từ khóa</span><input name="keyword" type="search" placeholder="Tìm tên tài sản hoặc từ khóa" autocomplete="off"></label>
        <label><span class="sr-only">Danh mục</span><select name="category"><option value="">Tất cả danh mục</option></select></label>
        <label><span class="sr-only">Sắp xếp</span><select name="sort"><option value="ENDING">Sắp kết thúc</option><option value="PRICE_ASC">Giá tăng dần</option><option value="PRICE_DESC">Giá giảm dần</option><option value="STEP_ASC">Bước giá tăng dần</option><option value="STEP_DESC">Bước giá giảm dần</option><option value="NEWEST">Phiên mới nhất</option><option value="STARTING">Sắp bắt đầu</option></select></label>
        <button class="btn btn-muted" type="button" id="home-toggle-filters" aria-expanded="false" aria-controls="home-extra-filters">Bộ lọc</button><button class="btn" type="submit">Tìm kiếm</button>
      </div>
      <div class="auction-home-filter-grid" id="home-extra-filters" hidden>
        <label>Giá từ (đ)<input name="minPrice" type="number" min="0" step="1000" placeholder="0"></label>
        <label>Giá đến (đ)<input name="maxPrice" type="number" min="0" step="1000" placeholder="Không giới hạn"></label>
        <label>Bước giá từ (đ)<input name="minStep" type="number" min="0" step="1000" placeholder="0"></label>
        <label>Bước giá đến (đ)<input name="maxStep" type="number" min="0" step="1000" placeholder="Không giới hạn"></label>
        <label>Tiền cọc tối đa (đ)<input name="maxDeposit" type="number" min="0" step="1000" placeholder="Không giới hạn"></label>
        <button class="btn btn-outline" id="home-clear-filters" type="button">Đặt lại bộ lọc</button>
      </div>
    </form>
    <div class="auction-home-list-head"><span id="home-auction-count" class="auction-home-total">Đang tải…</span></div>
    <div id="home-auction-results" class="auction-home-grid" aria-live="polite"><div class="loading">Đang tải phiên đấu giá…</div></div>
  </section>`;

  const mount=document.getElementById('home-auction-market');
  const stillHere=()=>document.getElementById('home-auction-market')===mount;
  const form=mount.querySelector('#home-auction-filters');
  const results=mount.querySelector('#home-auction-results');
  const count=mount.querySelector('#home-auction-count');
  let sessions=[];
  let status='ALL';
  let loaded=false;
  let loadError='';
  let limited=false;
  const numeric=value=>value===null||value===undefined||value===''?null:Number(value);
  const parseDate=value=>{
    if(!value)return null;
    const s=String(value);
    // AUC timestamps are stored in UTC in SQL Server; its JSON may omit Z.
    const d=new Date(/[zZ]$|[+-]\d\d:\d\d$/.test(s)?s:s+'Z');
    return Number.isNaN(d.getTime())?null:d;
  };
  const dateText=value=>parseDate(value)?.toLocaleString('vi-VN')||'Chưa xác định';
  const safeId=value=>{const n=Number(value);return Number.isSafeInteger(n)&&n>0?n:null;};
  const pick=(obj,...names)=>names.map(k=>obj?.[k]).find(v=>v!==undefined&&v!==null);
  const statusOf=raw=>String(pick(raw,'TrangThai','trangThai')||'').toUpperCase();
  function normalize(raw){
    const assetId=safeId(pick(raw,'MaTaiSan','maTaiSan'));
    const s=statusOf(raw);
    const price=numeric(pick(raw,'GiaHienTai','giaHienTai'))??numeric(pick(raw,'GiaKhoiDiem','giaKhoiDiem'));
    return {
      id:safeId(pick(raw,'MaPhien','maPhien')),
      assetId,
      title:String(pick(raw,'TenTaiSan','tenTaiSan')||'Tài sản đấu giá'),
      category:String(pick(raw,'TenDanhMuc','tenDanhMuc')||''),
      status:s,
      price,
      step:numeric(pick(raw,'BuocGia','buocGia')),
      deposit:numeric(pick(raw,'TienCocApDung','tienCocApDung')),
      start:pick(raw,'ThoiGianBatDau','thoiGianBatDau')||null,
      end:pick(raw,'ThoiGianKetThucHienTai','thoiGianKetThucHienTai')||null,
      imageId:safeId(pick(raw,'MaTepDaiDien','maTepDaiDien')),
      isPaused:s==='PAUSED'
    };
  }
  const displayStatus=s=>({ONGOING:'Đang diễn ra',UPCOMING:'Sắp diễn ra',ENDED:'Đã kết thúc',PAUSED:'Tạm dừng'})[s]||'Chưa xác định';
  const formatPrice=v=>v==null?'Chưa có':money(v);
  const smallBox=(label,value)=>`<div class="auction-home-stat"><span>${label}</span><strong>${e(value)}</strong></div>`;
  function card(x){
    const image=x.imageId&&x.assetId?`<img class="auction-home-product-image" loading="lazy" decoding="async" src="${ROOT}/products/${x.assetId}/files/${x.imageId}" alt="${e(x.title)}">`:'<span class="auction-home-placeholder" aria-hidden="true">◈</span>';
    const tag=x.status==='ONGOING'?'live':x.status==='UPCOMING'?'upcoming':x.status==='ENDED'?'ended':'paused';
    const priceLabel=x.status==='UPCOMING'?'Giá khởi điểm':'Giá hiện tại';
    return `<article class="auction-home-card">
      <a class="auction-home-photo" href="#/auctions/${x.id}" aria-label="Xem phiên đấu giá ${e(x.title)}">${image}<span class="auction-home-badge ${tag}">${displayStatus(x.status)}</span></a>
      <div class="auction-home-card-body">
        <span class="auction-home-category">${e(x.category||'Tài sản di sản')}</span>
        <h4><a href="#/auctions/${x.id}">${e(x.title)}</a></h4>
        <div class="auction-home-stats">
          <div class="auction-home-price"><span>${priceLabel}</span><strong>${e(formatPrice(x.price))}</strong></div>
          <div class="auction-home-meta">${smallBox('Bước giá',formatPrice(x.step))}${smallBox('Tiền cọc',formatPrice(x.deposit))}</div>
        </div>
        <div class="auction-home-end">${x.status==='UPCOMING'?'Bắt đầu':x.status==='ENDED'?'Kết thúc':'Dự kiến kết thúc'}: <strong>${e(dateText(x.status==='UPCOMING'?x.start:x.end))}</strong></div>
        <div class="auction-home-card-actions"><a class="btn btn-small" href="#/auctions/${x.id}">${x.status==='ONGOING'?'Vào phòng đấu giá':'Xem phiên đấu giá'}</a>${x.assetId?`<a class="btn btn-outline btn-small" href="#/product/${x.assetId}">Chi tiết tài sản</a>`:''}</div>
      </div></article>`;
  }
  function readFilters(){
    const d=new FormData(form);
    return Object.fromEntries([...d.entries()].map(([k,v])=>[k,String(v).trim()]));
  }
  function sortSessions(list,mode){
    const arr=[...list];
    const numericForSort=x=>x==null?Number.MAX_SAFE_INTEGER:x;
    if(mode==='PRICE_ASC')arr.sort((a,b)=>numericForSort(a.price)-numericForSort(b.price));
    else if(mode==='PRICE_DESC')arr.sort((a,b)=>(b.price??-1)-(a.price??-1));
    else if(mode==='STEP_ASC')arr.sort((a,b)=>numericForSort(a.step)-numericForSort(b.step));
    else if(mode==='STEP_DESC')arr.sort((a,b)=>(b.step??-1)-(a.step??-1));
    else if(mode==='NEWEST')arr.sort((a,b)=>(b.id||0)-(a.id||0));
    else if(mode==='STARTING')arr.sort((a,b)=>(parseDate(a.start)?.getTime()??Infinity)-(parseDate(b.start)?.getTime()??Infinity));
    else arr.sort((a,b)=>(parseDate(a.end)?.getTime()??Infinity)-(parseDate(b.end)?.getTime()??Infinity));
    return arr;
  }
  function bindPhotoFallback(container){
    container.querySelectorAll('.auction-home-photo img.auction-home-product-image').forEach(image=>{
      image.addEventListener('error',()=>{
        const placeholder=document.createElement('span');
        placeholder.className='auction-home-placeholder';
        placeholder.setAttribute('aria-hidden','true');
        placeholder.textContent='◈';
        image.replaceWith(placeholder);
      },{once:true});
    });
  }
  function redraw(){
    if(!stillHere()||!loaded)return;
    const f=readFilters();
    const minPrice=numeric(f.minPrice),maxPrice=numeric(f.maxPrice);
    const minStep=numeric(f.minStep),maxStep=numeric(f.maxStep),maxDeposit=numeric(f.maxDeposit);
    const invalid=(minPrice!==null&&maxPrice!==null&&minPrice>maxPrice)||(minStep!==null&&maxStep!==null&&minStep>maxStep);
    if(invalid){notify('Khoảng giá hoặc bước giá không hợp lệ: giá từ phải nhỏ hơn hoặc bằng giá đến.',true);return;}
    const found=sortSessions(sessions.filter(x=>{
      if(status!=='ALL' && !(status==='ONGOING'&&x.status==='PAUSED') && x.status!==status)return false;
      if(f.keyword&&!`${x.title} ${x.category}`.toLocaleLowerCase('vi').includes(f.keyword.toLocaleLowerCase('vi')))return false;
      if(f.category&&x.category!==f.category)return false;
      if(minPrice!==null&&(x.price===null||x.price<minPrice))return false;
      if(maxPrice!==null&&(x.price===null||x.price>maxPrice))return false;
      if(minStep!==null&&(x.step===null||x.step<minStep))return false;
      if(maxStep!==null&&(x.step===null||x.step>maxStep))return false;
      if(maxDeposit!==null&&(x.deposit===null||x.deposit>maxDeposit))return false;
      return true;
    }),f.sort);
    count.textContent=`${found.length} phiên${limited?' (trong 1.000 phiên mới nhất)':''}`;
    results.innerHTML=found.length?found.map(card).join(''):`<div class="auction-home-empty">${empty('Chưa có phiên phù hợp','Thử thay đổi trạng thái, khoảng giá hoặc các điều kiện lọc.')}</div>`;
    bindPhotoFallback(results);
    mount.querySelector('#home-live-count').textContent=String(sessions.filter(x=>x.status==='ONGOING').length);
  }
  mount.querySelectorAll('[data-home-status]').forEach(b=>b.addEventListener('click',()=>{
    status=b.dataset.homeStatus;
    mount.querySelectorAll('[data-home-status]').forEach(el=>{
      const selected=el.dataset.homeStatus===status;
      el.classList.toggle('active',selected);
      el.setAttribute('aria-pressed',String(selected));
    });
    redraw();
  }));
  const toggle=mount.querySelector('#home-toggle-filters'), extra=mount.querySelector('#home-extra-filters');
  toggle.addEventListener('click',()=>{extra.hidden=!extra.hidden;toggle.setAttribute('aria-expanded',String(!extra.hidden));});
  form.addEventListener('submit',ev=>{ev.preventDefault();redraw();});
  mount.querySelector('#home-clear-filters').addEventListener('click',()=>{
    form.reset();status='ALL';
    mount.querySelectorAll('[data-home-status]').forEach(b=>{
      b.classList.toggle('active',b.dataset.homeStatus==='ALL');
      b.setAttribute('aria-pressed',String(b.dataset.homeStatus==='ALL'));
    });redraw();
  });
  // Re-sort immediately; price filters are applied on submit to avoid reflow on every keystroke.
  form.elements.sort.addEventListener('change',redraw);
  app.querySelector('.hero .btn-group a[href="#/"]')?.addEventListener('click',ev=>{
    ev.preventDefault();mount.scrollIntoView({behavior:'smooth',block:'start'});
  });
  try{
    // API AUC returns a flat List<Map>, max 100 records per page.
    // Read up to ten pages; no frontend-generated auction statuses.
    const all=[];
    for(let page=0;page<10;page++){
      const value=await api(`/auctions?page=${page}&size=100`);
      if(!stillHere())return;
      const batch=Array.isArray(value)?value:Array.isArray(value?.content)?value.content:[];
      all.push(...batch);
      if(batch.length<100)break;
      if(page===9)limited=true;
    }
    // AUC now returns the public representative image ID and category with each session.
    // Do not make a second PRD request here: the public product endpoint has a page-size
    // limit of 50, while the old UI requested 100 and silently lost all image metadata.
    sessions=all.map(x=>normalize(x)).filter(x=>x.id&&['ONGOING','UPCOMING','ENDED','PAUSED'].includes(x.status));
    const categories=[...new Set(sessions.map(x=>x.category).filter(Boolean))].sort((a,b)=>a.localeCompare(b,'vi'));
    form.elements.category.insertAdjacentHTML('beforeend',categories.map(v=>`<option value="${e(v)}">${e(v)}</option>`).join(''));
    loaded=true;
    redraw();
  }catch(err){
    if(!stillHere())return;
    loadError=err.message;
    count.textContent='Không tải được dữ liệu';
    results.innerHTML=`<div class="auction-home-empty"><div class="notice error">Không thể tải danh sách phiên đấu giá: ${e(loadError)}. Kiểm tra Backend AUC hoặc đường dẫn /api/v1/auctions.</div></div>`;
  }
}

async function detail(id) {
  app.innerHTML=header('THÔNG TIN TÀI SẢN','Chi tiết tài sản')+'<div class="loading">Đang tải chi tiết…</div>';
  const asset=await api(`/products/${encodeURIComponent(id)}`);
  // Chỉ chọn ảnh công khai; nếu VIDEO đứng trước IMAGE, không dùng video làm src của img.
  const media=asset.tepCongKhai || asset.tepTin || [];
  const file=media.find(item=>String(item.loaiTep||'IMAGE').toUpperCase()==='IMAGE' && item.maTepTaiSan) || null;
  const src=file?`${ROOT}/products/${encodeURIComponent(id)}/files/${encodeURIComponent(file.maTepTaiSan)}`:null;
  app.innerHTML=`${header('CHỈ TÀI SẢN ĐÃ PHÊ DUYỆT',asset.tenTaiSan||`Tài sản ${id}`)}<div class="split"><section><div class="detail-img">${src?`<img src="${src}" alt="${e(asset.tenTaiSan)}">`:'◈'}</div></section><section class="panel"><span class="eyebrow">THÔNG TIN ĐẤU GIÁ</span><h2>${e(asset.tenTaiSan)}</h2><div class="kv"><span>Danh mục</span><strong>${e(asset.tenDanhMuc)}</strong></div><div class="kv"><span>Tình trạng</span><strong>${e(asset.tinhTrangTaiSan)}</strong></div><div class="kv"><span>Xuất xứ</span><strong>${e(asset.xuatXu)}</strong></div><div class="kv"><span>Địa điểm</span><strong>${e(asset.diaDiemTaiSan)}</strong></div><div class="kv"><span>Giá khởi điểm</span><strong>${money(asset.giaKhoiDiem)}</strong></div><div class="kv"><span>Bước giá</span><strong>${money(asset.buocGia)}</strong></div><h3>Mô tả</h3><p class="lede">${e(asset.moTa||'Chưa có mô tả.')}</p><div class="btn-group"><a href="#/auctions" class="btn">Xem phiên đấu giá</a><a href="#/" class="btn btn-outline">Về danh sách</a></div></section></div>`;
}
function login() {
  app.innerHTML=`<section class="center">${header('TÀI KHOẢN HUEBID','Đăng nhập','Chào mừng bạn trở lại! Vui lòng nhập thông tin để đăng nhập.')}<div class="panel"><form id="login-form" class="stack">
    ${field('email','Email hoặc số điện thoại','text',true,'','autocomplete="username"')}
    <div class="field"><label for="password">Mật khẩu</label><div class="password-input-wrap">
      <input id="password" name="password" type="password" required autocomplete="current-password">
      <button id="toggle-password" class="btn btn-outline password-toggle" type="button" aria-pressed="false">Hiện</button>
    </div></div>
    <label class="remember-login"><input type="checkbox" name="ghiNhoDangNhap"><span>Ghi nhớ đăng nhập</span></label>
    <button class="btn" type="submit">Đăng nhập</button>
    <p class="small muted">Quên mật khẩu? <a class="text-link" href="#/forgot-password">Khôi phục ngay</a>.</p>
    <p class="small muted">Chưa có tài khoản? <a class="text-link" href="#/register">Đăng ký tại đây</a>.</p>
    <div id="login-result" class="small"></div>
  </form></div></section>`;
  const form=document.getElementById('login-form');
  const password=form.elements.password;
  form.querySelector('#toggle-password').addEventListener('click',()=>{
    const visible=password.type==='password';
    password.type=visible?'text':'password';
    const toggle=form.querySelector('#toggle-password');
    toggle.textContent=visible?'Ẩn':'Hiện';
    toggle.setAttribute('aria-pressed',String(visible));
  });
  form.addEventListener('submit',async evt=>{
    evt.preventDefault();
    const button=form.querySelector('button[type=submit]');button.disabled=true;
    try{
      const remember=form.elements.ghiNhoDangNhap.checked;
      const resp=await api('/auth/login',{method:'POST',body:{
        emailHoacSoDienThoai:val(form,'email'),
        matKhau:rawVal(form,'password'),
        ghiNhoDangNhap:remember
      }});
      if(!resp.accessToken)throw new Error('API không trả accessToken.');
      session.token=resp.accessToken;session.userId=resp.maNguoiDung;
      session.roles=resp.vaiTro||[];session.email=val(form,'email');
      session.remember=remember;
      session.expiresAt=Date.now()+Number(resp.expiresIn||((remember?7*24*60:30)*60))*1000;
      saveSharedAuth();authLabel();notify('Đăng nhập thành công');
      location.hash=resp.trangThaiTaiKhoan==='PENDING_EKYC'?'#/ekyc':session.roles.includes('ADMIN')?'#/admin':session.roles.includes('SELLER')?'#/seller':'#/';
      render();
    }catch(err){document.getElementById('login-result').innerHTML=`<div class="notice error">${e(err.message)}</div>`;}
    finally{button.disabled=false;}
  });
}
function forgotPassword() {
  let capabilities = {
    emailAvailable: false,
    smsAvailable: false,
    emailDemoMode: false,
    smsDemoMode: false
  };
  let pendingIdentity = '';
  let pendingChannel = 'EMAIL';

  app.innerHTML = `
    <section class="center recovery-page">
      ${header('TÀI KHOẢN HUEBID','Khôi phục mật khẩu','Chọn phương thức nhận mã xác thực (OTP) qua Email hoặc số điện thoại đã liên kết với tài khoản.')}
      <div class="recovery-layout">
        <section class="panel recovery-main">
          <div class="recovery-step-heading">
            <span class="recovery-step-number">01</span>
            <div>
              <h2>Nhận mã xác minh</h2>
            </div>
          </div>

          <div class="recovery-channel-tabs" role="group" aria-label="Chọn kênh nhận OTP">
            <button class="recovery-channel active" type="button" data-channel="EMAIL" aria-pressed="true">
              <span class="recovery-channel-icon" aria-hidden="true">✉</span>
              <span><strong>Email</strong><small>Nhận mã qua hộp thư</small></span>
            </button>
            <button class="recovery-channel" type="button" data-channel="SMS" aria-pressed="false">
              <span class="recovery-channel-icon" aria-hidden="true">▣</span>
              <span><strong>SMS</strong><small>Nhận mã qua điện thoại</small></span>
            </button>
          </div>

          <form class="stack recovery-send-form" id="password-reset-send">
            <input type="hidden" name="kenhGui" value="EMAIL">
            <div class="field">
              <label id="reset-identifier-label" for="reset-identifier">Email đã đăng ký</label>
              <input id="reset-identifier" name="identifier" type="email" required
                     autocomplete="email" maxlength="255" placeholder="ten@email.com">
            </div>
            <div class="recovery-channel-info" id="reset-channel-note" aria-live="polite">
              <span class="recovery-info-icon" aria-hidden="true">i</span>
              <span>Đang kiểm tra cấu hình gửi OTP của máy chủ…</span>
            </div>
            <button class="btn recovery-send-button" type="submit" disabled>Đang kiểm tra kênh gửi…</button>
            <div id="reset-send-feedback" aria-live="polite"></div>
          </form>

          <div class="recovery-divider"><span>SAU KHI NHẬN ĐƯỢC MÃ</span></div>

          <div class="recovery-step-heading recovery-step-two">
            <span class="recovery-step-number">02</span>
            <div>
              <h2>Đặt mật khẩu mới</h2>
              <p>Nhập OTP và tạo mật khẩu mới cho tài khoản.</p>
            </div>
          </div>

          <form class="stack recovery-confirm-form" id="password-reset-confirm">
            <div class="field">
              <label for="reset-otp">Mã OTP gồm 6 chữ số</label>
              <input id="reset-otp" name="maOtp" type="text" required
                     inputmode="numeric" autocomplete="one-time-code"
                     maxlength="6" pattern="[0-9]{6}" placeholder="Nhập mã OTP">
            </div>
            <div class="recovery-password-grid">
              <div class="field">
                <label for="reset-new-password">Mật khẩu mới</label>
                <input id="reset-new-password" name="matKhauMoi" type="password" required
                       autocomplete="new-password" minlength="8" maxlength="100"
                       placeholder="Tối thiểu 8 ký tự">
              </div>
              <div class="field">
                <label for="reset-confirm-password">Nhập lại mật khẩu</label>
                <input id="reset-confirm-password" name="nhapLaiMatKhau" type="password" required
                       autocomplete="new-password" minlength="8" maxlength="100"
                       placeholder="Nhập lại mật khẩu">
              </div>
            </div>
            <p class="small muted recovery-password-rule">
              Mật khẩu cần có ít nhất 8 ký tự, gồm chữ hoa, chữ thường và chữ số.
            </p>
            <button class="btn recovery-confirm-button" type="submit">Xác nhận đổi mật khẩu</button>
            <div id="reset-confirm-feedback" aria-live="polite"></div>
          </form>
        </section>

        <aside class="panel recovery-aside">
          <div class="recovery-aside-heading">
            <span class="recovery-aside-icon" aria-hidden="true">⌑</span>
            <div><h3>Lưu ý bảo mật</h3><p>Giữ an toàn cho tài khoản HueBid.</p></div>
          </div>
          <ul class="recovery-security-list">
            <li><strong>OTP 6 chữ số</strong><span>Mỗi mã có hiệu lực trong 3 phút.</span></li>
            <li><strong>Chỉ sử dụng một lần</strong><span>Mã cũ sẽ bị vô hiệu sau khi đổi mật khẩu thành công.</span></li>
            <li><strong>Giới hạn xác minh</strong><span>Tối đa 5 lần nhập sai cho mỗi mã OTP.</span></li>
            <li><strong>Đăng nhập lại</strong><span>Tài khoản sẽ tự động đăng xuất khỏi các thiết bị khác sau khi bạn đổi mật khẩu thành công.</span></li>
          </ul>
          <div class="recovery-demo-note" id="reset-demo-note" hidden>
            <span class="recovery-demo-label">CHẾ ĐỘ DEMO</span>
            <strong>Mã OTP được ghi tại Terminal Backend</strong>
            <p>Đây là Email/SMS mô phỏng. Mở Terminal VS Code đang chạy Spring Boot để lấy mã; mã không hiển thị trên trình duyệt.</p>
          </div>
          <div class="recovery-channel-status" id="reset-channel-status">
            <span class="recovery-status-dot"></span>
            <span>Đang kiểm tra cấu hình gửi mã…</span>
          </div>
        </aside>
      </div>
      <p class="small muted recovery-back-link"><a class="text-link" href="#/login">← Quay lại đăng nhập</a></p>
    </section>`;

  const sendForm = app.querySelector('#password-reset-send');
  const confirmForm = app.querySelector('#password-reset-confirm');
  const channelInput = sendForm.elements.kenhGui;
  const identifier = sendForm.elements.identifier;
  const sendButton = sendForm.querySelector('button[type="submit"]');
  const note = app.querySelector('#reset-channel-note');
  const demoNote = app.querySelector('#reset-demo-note');
  const status = app.querySelector('#reset-channel-status');
  const sendFeedback = app.querySelector('#reset-send-feedback');
  const confirmFeedback = app.querySelector('#reset-confirm-feedback');
  const channelButtons = [...app.querySelectorAll('[data-channel]')];

  const activeChannelAvailable = () => channelInput.value === 'SMS'
    ? capabilities.smsAvailable
    : capabilities.emailAvailable;

  const updateChannel = () => {
    const channel = channelInput.value;
    const isSms = channel === 'SMS';
    const demoMode = isSms ? capabilities.smsDemoMode : capabilities.emailDemoMode;
    const available = activeChannelAvailable();

    channelButtons.forEach(button => {
      const active = button.dataset.channel === channel;
      button.classList.toggle('active', active);
      button.setAttribute('aria-pressed', String(active));
      if (button.dataset.channel === 'SMS') {
        button.disabled = !capabilities.smsAvailable;
        button.querySelector('small').textContent = capabilities.smsAvailable
          ? (capabilities.smsDemoMode ? 'Nhận mã qua tin nhắn điện thoại' : 'Gửi đến số đã xác minh')
          : 'Chưa cấu hình SMS';
      }
    });

    const label = app.querySelector('#reset-identifier-label');
    label.textContent = isSms ? 'Số điện thoại đã xác minh' : 'Email đã đăng ký';
    identifier.type = isSms ? 'tel' : 'email';
    identifier.placeholder = isSms ? '09xxxxxxxx' : 'ten@email.com';
    identifier.setAttribute('autocomplete', isSms ? 'tel' : 'email');
    identifier.setAttribute('inputmode', isSms ? 'numeric' : 'email');
    identifier.pattern = isSms ? '0[0-9]{9}' : '';
    identifier.maxLength = isSms ? 10 : 255;

    if (isSms) {
      note.innerHTML = demoMode
        ? '<span class="recovery-info-icon" aria-hidden="true">i</span><span><strong>Lưu ý:</strong> Tính năng gửi mã qua SMS chỉ áp dụng cho tài khoản đã hoàn tất xác minh danh tính (eKYC) và liên kết số điện thoại.</span>'
        : '<span class="recovery-info-icon" aria-hidden="true">i</span><span>SMS chỉ áp dụng cho tài khoản đã eKYC phê duyệt và số điện thoại hiện tại đã xác minh. Mã được gửi qua dịch vụ SMS đã cấu hình.</span>';
    } else {
      note.innerHTML = demoMode
        ? '<span class="recovery-info-icon" aria-hidden="true">i</span><span><strong>Mã xác thực gồm 6 chữ số sẽ được gửi đến địa chỉ email đã đăng ký tài khoản của bạn. Vui lòng kiểm tra cả hộp thư rác (Spam) nếu không thấy email.</span>'
        : '<span class="recovery-info-icon" aria-hidden="true">i</span><span>Mã OTP sẽ được gửi đến email đã đăng ký. Hãy kiểm tra cả thư mục Spam/Quảng cáo nếu chưa thấy thư.</span>';
    }

    sendButton.disabled = !available;
    sendButton.textContent = available
      ? (isSms ? 'Gửi mã SMS OTP' : 'Gửi mã Email OTP')
      : (isSms ? 'SMS chưa sẵn sàng' : 'Email chưa sẵn sàng');

    demoNote.hidden = true;
    if (demoMode) {
      demoNote.querySelector('strong').textContent = `Mã ${isSms ? 'SMS' : 'Email'} OTP mô phỏng được ghi tại Terminal`;
      demoNote.querySelector('p').textContent =
        'Mở Terminal VS Code đang chạy Spring Boot. Mỗi yêu cầu hợp lệ sẽ in mã OTP tại đó; đây không phải email/SMS thật.';
    }

    status.innerHTML = available
      ? `<span class="recovery-status-dot ready"></span><span>${isSms ? 'SMS' : 'Email'}: ${demoMode ? 'đang bật mô phỏng' : 'đã cấu hình gửi mã'}</span>`
      : `<span class="recovery-status-dot unavailable"></span><span>${isSms ? 'SMS' : 'Email'} chưa được cấu hình trên Backend.</span>`;
  };

  channelButtons.forEach(button => {
    button.addEventListener('click', () => {
      if (button.disabled) return;
      channelInput.value = button.dataset.channel;
      sendFeedback.innerHTML = '';
      updateChannel();
    });
  });

  api('/auth/password-reset/capabilities').then(result => {
    capabilities = {
      emailAvailable: Boolean(result?.emailAvailable),
      smsAvailable: Boolean(result?.smsAvailable),
      emailDemoMode: Boolean(result?.emailDemoMode),
      smsDemoMode: Boolean(result?.smsDemoMode)
    };
    if (!capabilities.emailAvailable && capabilities.smsAvailable) {
      channelInput.value = 'SMS';
    }
    updateChannel();
  }).catch(() => {
    capabilities = {
      emailAvailable: false,
      smsAvailable: false,
      emailDemoMode: false,
      smsDemoMode: false
    };
    updateChannel();
    note.innerHTML = '<span class="recovery-info-icon" aria-hidden="true">!</span><span>Không đọc được cấu hình OTP từ Backend. Hãy kiểm tra Spring Boot cổng 8080.</span>';
  });

  updateChannel();

  sendForm.addEventListener('submit', async event => {
    event.preventDefault();
    if (!activeChannelAvailable()) {
      sendFeedback.innerHTML = '<div class="notice error">Kênh nhận OTP hiện chưa được cấu hình.</div>';
      return;
    }
    const channel = channelInput.value;
    const entered = identifier.value.trim();
    if (channel === 'SMS' && !/^0\d{9}$/.test(entered)) {
      sendFeedback.innerHTML = '<div class="notice error">Số điện thoại phải gồm 10 chữ số và bắt đầu bằng 0.</div>';
      return;
    }
    if (channel === 'EMAIL' && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(entered)) {
      sendFeedback.innerHTML = '<div class="notice error">Vui lòng nhập email đúng định dạng.</div>';
      return;
    }

    sendButton.disabled = true;
    sendButton.textContent = 'Đang tạo và gửi mã OTP…';
    sendFeedback.innerHTML = '';
    try {
      await api('/auth/password-reset/send', {
        method: 'POST',
        body: { emailHoacSoDienThoai: entered, kenhGui: channel }
      });
      pendingIdentity = entered;
      pendingChannel = channel;
      const demoMode = channel === 'SMS' ? capabilities.smsDemoMode : capabilities.emailDemoMode;
      sendFeedback.innerHTML = demoMode
        ? '<div class="notice recovery-success"><strong>Đã tiếp nhận yêu cầu.</strong><br>Mở Terminal VS Code đang chạy Backend và tìm dòng <code>HUEBID DEMO OTP</code> để lấy mã 6 chữ số. Nếu tài khoản không đủ điều kiện, hệ thống sẽ không tạo mã.</div>'
        : '<div class="notice recovery-success"><strong>Đã tiếp nhận yêu cầu.</strong><br>Nếu thông tin hợp lệ, mã OTP đã được gửi đến kênh đã chọn. Hãy kiểm tra hộp thư hoặc tin nhắn.</div>';
      notify('Đã tiếp nhận yêu cầu khôi phục mật khẩu.');
      confirmForm.querySelector('#reset-otp').focus();
    } catch (error) {
      sendFeedback.innerHTML = `<div class="notice error">${e(error.message)}</div>`;
    } finally {
      updateChannel();
    }
  });

  confirmForm.addEventListener('submit', async event => {
    event.preventDefault();
    const button = confirmForm.querySelector('button[type="submit"]');
    button.disabled = true;
    button.textContent = 'Đang xác minh OTP…';
    confirmFeedback.innerHTML = '';
    try {
      if (!pendingIdentity) throw new Error('Hãy gửi OTP trước khi đổi mật khẩu.');
      const maOtp = val(confirmForm, 'maOtp');
      const matKhauMoi = rawVal(confirmForm, 'matKhauMoi');
      const nhapLaiMatKhau = rawVal(confirmForm, 'nhapLaiMatKhau');
      if (!/^\d{6}$/.test(maOtp)) throw new Error('OTP phải gồm đúng 6 chữ số.');
      if (!/^(?=.*[a-z])(?=.*[A-Z])(?=.*\d).{8,100}$/.test(matKhauMoi)) {
        throw new Error('Mật khẩu cần từ 8 ký tự, gồm chữ hoa, chữ thường và chữ số.');
      }
      if (matKhauMoi !== nhapLaiMatKhau) throw new Error('Nhập lại mật khẩu chưa khớp.');

      await api('/auth/password-reset/confirm', {
        method: 'POST',
        body: {
          emailHoacSoDienThoai: pendingIdentity,
          kenhGui: pendingChannel,
          maOtp,
          matKhauMoi,
          nhapLaiMatKhau
        }
      });

      session.token = null;
      session.userId = null;
      session.roles = [];
      session.email = null;
      session.remember = false;
      session.expiresAt = null;
      saveSharedAuth();
      authLabel();
      confirmFeedback.innerHTML = '<div class="notice recovery-success"><strong>Đổi mật khẩu thành công.</strong><br>Vui lòng đăng nhập lại bằng mật khẩu mới.</div>';
      notify('Đổi mật khẩu thành công.');
      setTimeout(() => {
        if (location.hash === '#/forgot-password') location.hash = '#/login';
      }, 1400);
    } catch (error) {
      confirmFeedback.innerHTML = `<div class="notice error">${e(error.message)}</div>`;
    } finally {
      button.disabled = false;
      button.textContent = 'Xác nhận đổi mật khẩu';
    }
  });
}

function register() {
  app.innerHTML=`<section class="center">${header('TÀI KHOẢN HUEBID','Đăng ký tài khoản','Tạo tài khoản, xác minh OTP, hoàn thành xác minh danh tính và chờ quản trị viên phê duyệt.')}
    <div class="panel"><form id="register-form" class="stack">
      ${field('hoTen','Họ và tên','text',true,'','autocomplete="name" maxlength="150"')}
      ${field('soDienThoai','Số điện thoại','tel',true,'','autocomplete="tel" inputmode="numeric" pattern="0[0-9]{9}" title="Nhập 10 chữ số, bắt đầu bằng 0"')}
      ${field('email','Email','email',true,'','autocomplete="email" maxlength="255"')}
      ${field('matKhau','Mật khẩu','password',true,'','autocomplete="new-password" minlength="8" maxlength="100" pattern="(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9]).{8,100}" title="Tối thiểu 8 ký tự, gồm chữ hoa, chữ thường và số"')}
      ${field('nhapLaiMatKhau','Nhập lại mật khẩu','password',true,'','autocomplete="new-password" minlength="8" maxlength="100"')}
      <p class="small muted">Mật khẩu cần ít nhất 8 ký tự, có chữ hoa, chữ thường và chữ số.</p>
      <button class="btn" type="submit">Tạo tài khoản</button>
      <p class="small muted">Đã có tài khoản? <a class="text-link" href="#/login">Đăng nhập</a>.</p>
      <div id="register-result"></div>
    </form></div></section>`;
  document.getElementById('register-form').addEventListener('submit',async ev=>{
    ev.preventDefault();const form=ev.currentTarget;
    const body=Object.fromEntries(new FormData(form).entries());
    if(body.matKhau!==body.nhapLaiMatKhau){notify('Mật khẩu nhập lại không khớp.',true);return;}
    const button=form.querySelector('button[type=submit]');button.disabled=true;
    try{
      const res=await api('/auth/register',{method:'POST',body});
      // Keep only the account identifiers for OTP verification.
      // Do not keep the plaintext password in the in-memory registration object.
      const registration={maNguoiDung:res.maNguoiDung,email:body.email,soDienThoai:body.soDienThoai};
      showRegistrationOtp(registration);
      await sendRegistrationOtp(registration);
    }catch(err){notify(err.message,true);button.disabled=false;}
  });
}
function showRegistrationOtp(registration,message=''){
  app.innerHTML=`<section class="center">${header('HUEBID / XÁC MINH','Xác minh OTP','Vui lòng nhập mã xác thực (OTP) để kích hoạt tài khoản và tiếp tục bước xác minh danh tính.')}
    <div class="panel"Mã OTP mới đã được gửi. Vui lòng kiểm tra hộp thư của bạn.<strong>${e(registration.email)}</strong>.</div>
      <form id="registration-otp-form" class="stack">
        ${field('maOtp','Nhập mã OTP','text',true,'','inputmode="numeric" autocomplete="one-time-code" maxlength="6" pattern="[0-9]{6}"')}
        <button class="btn" type="submit">Xác minh OTP</button>
      </form>
      <button id="resend-registration-otp" class="btn btn-outline" type="button">Gửi lại OTP</button>
      <div id="otp-result" class="small" aria-live="polite">${message?`<div class="notice">${e(message)}</div>`:''}</div>
    </div></section>`;
  document.getElementById('registration-otp-form').addEventListener('submit',async ev=>{
    ev.preventDefault();
    const form=ev.currentTarget;
    const button=form.querySelector('button[type=submit]');
    const code=val(form,'maOtp');

    if(!/^\d{6}$/.test(code)){
      notify('OTP phải gồm đúng 6 chữ số.',true);
      return;
    }

    const userId=Number(registration.maNguoiDung);
    if(!Number.isSafeInteger(userId) || userId<=0){
      document.getElementById('otp-result').innerHTML=
        '<div class="notice error">Không xác định được mã tài khoản. Vui lòng đăng ký lại hoặc liên hệ quản trị viên.</div>';
      return;
    }

    button.disabled=true;
    try{
      // This request verifies OTP only. Do not auto-login here:
      // after successful verification, return the user to the login page.
      await api('/auth/otp/registration/verify',{
        method:'POST',
        body:{maNguoiDung:userId,maOtp:code}
      });

      document.getElementById('otp-result').innerHTML=
        '<div class="notice">Xác minh OTP thành công. Tài khoản đã được tạo. Đang chuyển về trang đăng nhập…</div>';
      notify('Đăng ký và xác minh OTP thành công. Vui lòng đăng nhập.');
      button.disabled=true;

      setTimeout(()=>{
        location.hash='#/login';
        render();
      },1500);
    }catch(err){
      document.getElementById('otp-result').innerHTML=
        `<div class="notice error">Xác minh OTP chưa thành công: ${e(err.message)}</div>`;
      button.disabled=false;
    }
  });
  document.getElementById('resend-registration-otp').addEventListener('click',()=>sendRegistrationOtp(registration));
}
async function sendRegistrationOtp(registration){
  const result=document.getElementById('otp-result');
  try{
    const response=await api('/auth/otp/registration/send',{method:'POST',body:{maNguoiDung:Number(registration.maNguoiDung),kenhGui:'EMAIL'}});
    if(result)result.innerHTML=`<div class="notice">${e(response.message||'OTP đã được gửi qua email.')}</div>`;
  }catch(err){
    if(result)result.innerHTML=`<div class="notice error">Tài khoản đã được tạo nhưng chưa gửi được OTP: ${e(err.message)}. Bạn có thể thử gửi lại sau thời gian chờ.</div>`;
  }
}

async function ekycPage(){
  if(!session.token){location.hash='#/login';return;}
  const me=await api('/account/me',{auth:true});
  if(me.trangThaiTaiKhoan!=='PENDING_EKYC'){
    app.innerHTML=header('ACC / eKYC','Không thể mở hồ sơ eKYC')+
      `<div class="notice">Trạng thái tài khoản hiện tại: ${e(statusLabel(me.trangThaiTaiKhoan))}. Chỉ tài khoản đã xác minh OTP và đang chờ eKYC mới được nộp hồ sơ.</div><a href="#/account" class="btn">Về hồ sơ tài khoản</a>`;
    return;
  }
  let draft=await api('/account/ekyc/me',{auth:true});
  if(draft?.trangThai==='EKYC_REVIEWING'){
    app.innerHTML=header('ACC / eKYC','Hồ sơ đang chờ duyệt','Hồ sơ đã được gửi đến quản trị viên. Bạn không cần gửi lại.')+
      '<div class="panel"><div class="notice warn"><strong>Đang chờ quản trị viên phê duyệt.</strong><br>Sau khi được phê duyệt, tài khoản sẽ được kích hoạt và mở quyền tham gia đấu giá, đăng bán tài sản.</div><a href="#/account" class="btn btn-outline">Về tài khoản</a></div>';
    return;
  }
  if(draft?.trangThai==='APPROVED'){
    app.innerHTML=header('ACC / eKYC','Đã xác minh','Hồ sơ eKYC đã được phê duyệt.')+'<div class="notice">Tài khoản của bạn đã được xác minh.</div><a href="#/account" class="btn">Về tài khoản</a>';
    return;
  }
  if(!draft || draft.trangThai==='REJECTED')draft=await api('/account/ekyc/draft',{method:'POST',auth:true});
  let faceSessionId='';
  const statusLine=()=>`<div class="kv"><span>Trạng thái hồ sơ</span>${state(draft?.trangThai||'PENDING_EKYC')}</div>
    <div class="kv"><span>Ảnh CCCD mặt trước</span><strong>${draft?.daTaiMatTruoc?'Đã tải':'Chưa tải'}</strong></div>
    <div class="kv"><span>Ảnh CCCD mặt sau</span><strong>${draft?.daTaiMatSau?'Đã tải':'Chưa tải'}</strong></div>`;
  app.innerHTML=`${header('XÁC THỰC TÀI KHOẢN','Xác minh danh tính','Vui lòng tải lên hai mặt CCCD, kiểm tra thông tin trích xuất và hoàn tất xác thực khuôn mặt để mở khóa tính năng giao dịch.')}
    <div class="split"><section class="panel"><h2>1. Tải ảnh căn cước</h2>
      <div class="field"><label for="ekyc-front">Mặt trước CCCD (JPG/PNG, tối đa 5 MB)</label><input id="ekyc-front" type="file" accept="image/jpeg,image/png"></div>
      <button id="upload-front" class="btn btn-outline" type="button">Tải mặt trước</button>
      <div class="field" style="margin-top:16px"><label for="ekyc-back">Mặt sau CCCD (JPG/PNG, tối đa 5 MB)</label><input id="ekyc-back" type="file" accept="image/jpeg,image/png"></div>
      <button id="upload-back" class="btn btn-outline" type="button">Tải mặt sau</button>
      <div id="ekyc-file-status">${statusLine()}</div>
    </section><section class="panel"><h2>2. Đọc thông tin CCCD</h2>
      <p class="small muted">Hệ thống sẽ tự động trích xuất thông tin từ ảnh CCCD. Vui lòng kiểm tra và chỉnh sửa nếu có sai sót.</p>
      <button id="run-ocr" class="btn" type="button">Đọc thông tin CCCD</button>
      <form id="ekyc-submit-form" class="stack" style="margin-top:16px">
        ${field('soCccd','Số CCCD','text',true,'','inputmode="numeric" pattern="[0-9]{12}" maxlength="12"')}
        ${field('hoTen','Họ và tên trên CCCD','text',true,'','maxlength="150"')}
        ${field('ngaySinh','Ngày sinh','date',true)}
        <h3>3. Xác minh khuôn mặt</h3>
        <button id="start-face" class="btn btn-outline" type="button">Bắt đầu xác thực khuôn mặt</button>
        <div id="face-session-info" class="small muted">Chưa thực hiện xác thực khuôn mặt.</div>
        <input type="hidden" name="faceSessionId" id="faceSessionId">
        <button class="btn" type="submit">Gửi hồ sơ để xét duyệt</button>
      </form>
      <div id="ekyc-result" aria-live="polite"></div>
    </section></div>
    <div class="notice warn">Cam kết bảo mật: Thông tin và hình ảnh CCCD của bạn được mã hóa an toàn, chỉ sử dụng cho mục đích xác minh danh tính theo quy định và tuyệt đối không chia sẻ cho bên thứ ba.</div>`;
  const refreshStatus=()=>{const node=document.getElementById('ekyc-file-status');if(node)node.innerHTML=statusLine();};
  for(const side of ['front','back']){
    document.getElementById(`upload-${side}`).addEventListener('click',async()=>{
      const input=document.getElementById(`ekyc-${side}`);const file=input.files?.[0];
      if(!file){notify('Chọn ảnh trước khi tải lên.',true);return;}
      const fd=new FormData();fd.append('file',file);
      try{draft=await api(`/account/ekyc/files/${side}`,{method:'POST',body:fd,multipart:true,auth:true});refreshStatus();notify(`Đã tải ảnh ${side==='front'?'mặt trước':'mặt sau'} vào vùng lưu trữ riêng tư.`);}
      catch(err){notify(err.message,true);}
    });
  }
  document.getElementById('run-ocr').addEventListener('click',async()=>{
    try{
      const ocr=await api('/account/ekyc/ocr/preview',{method:'POST',auth:true});
      const form=document.getElementById('ekyc-submit-form');
      form.elements.soCccd.value=ocr.soCccd||'';form.elements.hoTen.value=ocr.hoTen||'';form.elements.ngaySinh.value=ocr.ngaySinh||'';
      document.getElementById('ekyc-result').innerHTML='<div class="notice">Đã đọc thông tin. Hãy đối chiếu với CCCD trước khi tiếp tục.</div>';
    }catch(err){document.getElementById('ekyc-result').innerHTML=`<div class="notice error">${e(err.message)}</div>`;}
  });
  document.getElementById('start-face').addEventListener('click',async()=>{
    try{
      const face=await api('/account/ekyc/face/session',{method:'POST',auth:true});faceSessionId=face.sessionId||'';
      document.getElementById('faceSessionId').value=faceSessionId;
      const link=String(face.captureUrl||'').startsWith('https://')||String(face.captureUrl||'').startsWith('http://')
        ? `<a class="text-link" href="${e(face.captureUrl)}" target="_blank" rel="noopener noreferrer">Mở trang xác minh khuôn mặt</a>`
        : 'Phiên đã tạo; nhà cung cấp không yêu cầu mở trang chụp riêng.';
      document.getElementById('face-session-info').innerHTML=`Đã tạo phiên: <strong>${e(faceSessionId)}</strong><br>${link}`;
    }catch(err){document.getElementById('face-session-info').innerHTML=`<span class="notice error">${e(err.message)}</span>`;}
  });
  document.getElementById('ekyc-submit-form').addEventListener('submit',async ev=>{
    ev.preventDefault();const form=ev.currentTarget;
    if(!faceSessionId){notify('Hãy tạo phiên xác minh khuôn mặt trước.',true);return;}
    const body={soCccd:val(form,'soCccd'),hoTen:val(form,'hoTen'),ngaySinh:val(form,'ngaySinh'),faceSessionId};
    const button=form.querySelector('button[type=submit]');button.disabled=true;
    try{
      draft=await api('/account/ekyc/submit',{method:'POST',body,auth:true});
      notify('Đã gửi hồ sơ xác minh danh tính. Tài khoản đang chờ quản trị viên duyệt.');location.hash='#/account';render();
    }catch(err){document.getElementById('ekyc-result').innerHTML=`<div class="notice error">${e(err.message)}</div>`;button.disabled=false;}
  });
}

async function seller() {
  requireRole('SELLER');app.innerHTML=header('TRUNG TÂM NGƯỜI BÁN','Tài sản của tôi','Đăng tải thông tin và gửi yêu cầu thẩm định tài sản trước khi lên sàn." hoặc "Quản lý danh sách tài sản và theo dõi quá trình kiểm định.')+'<div class="btn-group"><a href="#/seller/new" class="btn">+ Tạo tài sản mới</a><a href="#/seller/reviews" class="btn btn-outline">Theo dõi kết quả duyệt</a></div><div id="seller-list" class="loading">Đang tải danh sách…</div>';
  try{
    const res=await api('/seller/products/mine?page=0&size=50',{auth:true});
    const items=res.content || [];
    document.getElementById('seller-list').innerHTML=items.length?`<div class="table-wrap"><table><thead><tr><th>Mã</th><th>Tên tài sản</th><th>Trạng thái</th><th>Giá khởi điểm</th><th>Thao tác</th></tr></thead><tbody>${items.map(x=>`<tr><td>${e(x.maTaiSanHienThi||('#'+x.maTaiSan))}</td><td>${e(x.tenTaiSan)}</td><td>${state(x.trangThaiYeuCau)}</td><td>${money(x.giaKhoiDiem)}</td><td><a class="btn btn-small btn-outline" href="#/seller/product/${e(x.maTaiSan)}">Xem chi tiết</a></td></tr>`).join('')}</tbody></table></div>`:empty('Chưa có sản phẩm của bạn','Nhấn “Tạo tài sản mới” để bắt đầu.');
  }catch(err){document.getElementById('seller-list').innerHTML=`<div class="notice error">${e(err.message)}</div>`;}
}
async function newProduct(){
  requireRole('SELLER');
  app.innerHTML=header('NGƯỜI BÁN / TÀI SẢN','Đăng ký tài sản mới','Chọn tên danh mục quen thuộc. Hệ thống tự quy đổi mã danh mục và cấp mã tài sản.')+
    '<div class="panel loading">Đang tải danh mục tài sản…</div>';
  let categories;
  try{categories=await api('/product-categories',{auth:true});}
  catch(err){app.innerHTML=header('NGƯỜI BÁN / TÀI SẢN','Không tải được danh mục')+`<div class="notice error">${e(err.message)}</div><a href="#/seller" class="btn btn-outline">Quay lại</a>`;return;}
  // Chỉ hiện danh mục gốc (ví dụ: 'Biển số xe', 'Đồ cổ'). Mã danh mục vẫn là value.
  const rootCategories=Array.isArray(categories)
    ? categories.filter(c=>c.maDanhMucCha===null) : [];
  if(!rootCategories.length){app.innerHTML=header('NGƯỜI BÁN / TÀI SẢN','Chưa có danh mục')+'<div class="notice error">Database chưa có danh mục gốc đang hoạt động. Kiểm tra danh mục tài sản.</div>';return;}
  app.innerHTML=`${header('NGƯỜI BÁN / TÀI SẢN','Đăng ký tài sản mới','Vui lòng điền đầy đủ thông tin mô tả và mức giá đề xuất để tạo hồ sơ tài sản.')}
    <div class="seller-progress"><span class="current"><b>1</b> Thông tin &amp; giá</span><span><b>2</b> Hồ sơ tài sản</span><span><b>3</b> Gửi kiểm duyệt</span></div><form class="panel" id="new-product"><h3>Thông tin tài sản</h3><div class="form-grid">
      <div class="field"><label for="maDanhMuc">Loại tài sản *</label><select id="maDanhMuc" name="maDanhMuc" required><option value="">-- Chọn loại tài sản --</option>${rootCategories.map(c=>`<option value="${e(c.maDanhMuc)}">${e(c.tenDanhMuc)}</option>`).join('')}</select></div>
      ${field('tenTaiSan','Tên tài sản *','text',true,'','maxlength="255"')}
      <div class="field full"><label for="moTa">Mô tả tài sản</label><textarea name="moTa" id="moTa" required maxlength="100000"></textarea></div>
      ${field('tinhTrangTaiSan','Tình trạng tài sản','text',true,'','maxlength="500"')}
      ${field('xuatXu','Xuất xứ','text',false,'','maxlength="255"')}
      ${field('diaDiemTaiSan','Địa điểm tài sản','text',false,'','maxlength="500"')}
      ${field('ghiChuSoHuu','Ghi chú sở hữu','text',false,'','maxlength="1000"')}
      <h3 class="field full draft-divider">Giá và điều kiện đấu giá</h3>
      ${field('giaKhoiDiem','Giá khởi điểm (VNĐ)','number',false,'','min="1" step="1"')}
      ${field('giaDuTru','Giá bán tối thiểu / Giá kỳ vọng (VNĐ)','number',false,'','min="1" step="1"')}
      ${field('buocGia','Bước giá (VNĐ)','number',false,'','min="1" step="1"')}
      ${field('tienCocDeXuat','Tiền cọc đề xuất (VNĐ)','number',false,'','min="1" step="1"')}
    </div><div class="spacer"></div><div class="btn-group"><button class="btn" type="submit">Lưu bản nháp</button><a href="#/seller" class="btn btn-outline">Hủy</a></div>
    <div class="notice warn">Lưu ý: Sau khi lưu bản nháp, bạn cần tải lên hình ảnh thực tế và giấy tờ chứng minh nguồn gốc sở hữu ở bước tiếp theo trước khi gửi yêu cầu kiểm duyệt.</div></form>`;
  document.getElementById('new-product').addEventListener('submit',async ev=>{
    ev.preventDefault();const form=ev.currentTarget;const button=form.querySelector('button[type=submit]');button.disabled=true;
    const body={};
    ['tenTaiSan','moTa','tinhTrangTaiSan','xuatXu','diaDiemTaiSan','ghiChuSoHuu'].forEach(n=>body[n]=val(form,n)||null);
    body.maDanhMuc=Number(val(form,'maDanhMuc'));
    ['giaKhoiDiem','giaDuTru','buocGia','tienCocDeXuat'].forEach(n=>body[n]=val(form,n)===''?null:Number(val(form,n)));
    body.thoiGianBatDauDeXuat=null;body.thoiGianKetThucDeXuat=null;
    try{
      const res=await api('/seller/products/draft',{method:'POST',body,auth:true});
      notify(`Đã lưu bản nháp ${res.maTaiSanHienThi||('#'+res.maTaiSan)} vào database.`);
      location.hash=`#/seller/product/${res.maTaiSan}`;
    }catch(err){notify(err.message,true);button.disabled=false;}
  });
}

async function sellerProduct(id){
  requireRole('SELLER');app.innerHTML=header('NGƯỜI BÁN / TÀI SẢN',`Tài sản #${id}`)+'<div class="loading">Đang tải…</div>';
  const product=await api(`/seller/products/${encodeURIComponent(id)}`,{auth:true});
  app.innerHTML=`${header('NGƯỜI BÁN / CHI TIẾT',product.tenTaiSan||`Tài sản ${id}`)}<div class="split"><section class="panel"><span class="eyebrow">THÔNG TIN</span><h3>${e(product.tenTaiSan)}</h3><p>${e(product.moTa)}</p><div class="kv"><span>Mã tài sản</span><strong>${e(product.maTaiSanHienThi||('#'+product.maTaiSan))}</strong></div><div class="kv"><span>Trạng thái</span>${state(product.trangThaiYeuCau)}</div><div class="kv"><span>Giá khởi điểm</span><strong>${money(product.giaKhoiDiem)}</strong></div><div class="kv"><span>Mã yêu cầu</span><strong>${e(product.maYeuCau)}</strong></div><div class="btn-group" style="margin-top:18px"><button id="submit-product" class="btn">Gửi kiểm duyệt</button><a href="#/seller/reviews" class="btn btn-outline">Lịch sử duyệt</a></div><div class="notice warn">Trước khi gửi cần ít nhất 1 IMAGE và 1 DOCUMENT theo quy tắc PRD-04 hiện tại. Chỉ dùng hồ sơ giả lập khi kiểm thử.</div></section><section class="panel"><span class="eyebrow">TỆP TÀI SẢN</span><h3>Tải ảnh và hồ sơ</h3><form id="file-form" class="stack"><div class="field"><label for="file-type">Loại tệp</label><select name="type" id="file-type"><option value="IMAGE">IMAGE – Ảnh</option><option value="VIDEO">VIDEO – Video</option><option value="DOCUMENT">DOCUMENT – Hồ sơ riêng tư</option></select></div>${field('displayOrder','Thứ tự hiển thị','number',false,'0','min="0"')}<div class="field"><label for="asset-file">Chọn tệp</label><input id="asset-file" name="file" type="file" required></div><button class="btn btn-outline">Upload tệp</button></form><div id="product-files" class="loading">Đang tải danh sách tệp…</div></section></div>`;
  document.getElementById('submit-product').addEventListener('click',async()=>{
    if(!window.confirm('Gửi sản phẩm này cho quản trị viên kiểm duyệt?'))return;
    try{await api(`/seller/products/${id}/submit`,{method:'POST',auth:true});notify('Đã gửi yêu cầu kiểm duyệt.');sellerProduct(id);}catch(err){notify(err.message,true);}
  });
  document.getElementById('file-form').addEventListener('submit',async ev=>{
    ev.preventDefault();const f=ev.currentTarget;const fd=new FormData(f);
    const type=String(fd.get('type'));const order=String(fd.get('displayOrder')||0);const file=fd.get('file');
    if(!(file instanceof File)||file.size===0){notify('Vui lòng chọn một tệp hợp lệ.',true);return;}
    const body=new FormData();body.append('file',file);
    try{await api(`/seller/products/${id}/files?type=${encodeURIComponent(type)}&displayOrder=${encodeURIComponent(order)}`,{method:'POST',body,multipart:true,auth:true});notify('Tải tệp thành công.');f.reset();loadFiles(id);}catch(err){notify(err.message,true);}
  });
  loadFiles(id);
}
async function loadFiles(id) {
  const target=document.getElementById('product-files');if(!target)return;
  try{
    const files=await api(`/seller/products/${id}/files`,{auth:true});
    target.innerHTML=files.length?`<div class="table-wrap"><table><thead><tr><th>Tệp</th><th>Loại</th><th>Thao tác</th></tr></thead><tbody>${files.map(f=>`<tr><td>${e(f.tenTepGoc)}</td><td>${e(f.loaiTep)}</td><td><button class="btn btn-small btn-muted" data-download="${e(f.maTepTaiSan)}">Tải xuống</button> <button class="btn btn-small btn-danger" data-delete="${e(f.maTepTaiSan)}">Xóa</button></td></tr>`).join('')}</tbody></table></div>`:empty('Chưa có tệp','Hãy upload IMAGE và DOCUMENT giả lập.');
    target.querySelectorAll('[data-download]').forEach(btn=>btn.addEventListener('click',()=>downloadFile(`/seller/products/${id}/files/${btn.dataset.download}/download`)));
    target.querySelectorAll('[data-delete]').forEach(btn=>btn.addEventListener('click',async()=>{
      if(!window.confirm('Xóa tệp này?'))return;
      try{await api(`/seller/products/${id}/files/${btn.dataset.delete}`,{method:'DELETE',auth:true});notify('Đã xóa tệp.');loadFiles(id);}catch(err){notify(err.message,true);}
    }));
  }catch(err){target.innerHTML=`<div class="notice error">${e(err.message)}</div>`;}
}
async function downloadFile(path) {
  if(!session.token){notify('Hãy đăng nhập.',true);return;}
  try{
    const resp=await fetch(ROOT+path,{headers:{Authorization:`Bearer ${session.token}`},cache:'no-store'});
    if(!resp.ok)throw new Error(`Không tải được tệp (HTTP ${resp.status})`);
    const blob=await resp.blob();const cd=resp.headers.get('content-disposition')||'';
    const name=/filename\*?=(?:UTF-8''|"?)([^";]+)/i.exec(cd)?.[1]||'HueBid_Document';
    const url=URL.createObjectURL(blob);const a=document.createElement('a');a.href=url;
    try{a.download=decodeURIComponent(name.replace(/^"|"$/g,''));}catch{a.download='HueBid_Document';}
    a.click();setTimeout(()=>URL.revokeObjectURL(url),60000);
  }catch(err){notify(err.message,true);}
}
async function sellerReviews() {
  requireRole('SELLER');app.innerHTML=header('THEO DÕI KIỂM DUYỆT','Kết quả đăng bán','Theo dõi tiến độ và lịch sử thẩm định hồ sơ đăng bán từ Ban quản trị.')+'<div id="reviews" class="loading">Đang tải danh sách…</div>';
  try{
    const page=await api('/seller/product-reviews?page=0&size=50&status=ALL',{auth:true});
    const items=page.content||[];
    document.getElementById('reviews').innerHTML=items.length?`<div class="table-wrap"><table><thead><tr><th>Mã yêu cầu</th><th>Tài sản</th><th>Trạng thái</th><th>Chi tiết</th></tr></thead><tbody>${items.map(x=>`<tr><td>#${e(x.maYeuCau)}</td><td>${e(x.tenTaiSan||x.maTaiSan)}</td><td>${state(x.trangThaiYeuCau)}</td><td><button class="btn btn-small btn-outline" data-review="${e(x.maYeuCau)}">Xem lịch sử</button></td></tr>`).join('')}</tbody></table></div><div id="review-detail"></div>`:empty('Chưa có yêu cầu','Tạo bản nháp và gửi để theo dõi kết quả.');
    document.querySelectorAll('[data-review]').forEach(btn=>btn.addEventListener('click',async()=>{
      try{const res=await api(`/seller/product-reviews/${btn.dataset.review}`,{auth:true});
        document.getElementById('review-detail').innerHTML=`<div class="panel"><h3>Chi tiết yêu cầu #${e(btn.dataset.review)}</h3><pre class="small" style="white-space:pre-wrap;overflow-wrap:anywhere">${e(JSON.stringify(res,null,2))}</pre></div>`;
      }catch(err){notify(err.message,true);}
    }));
  }catch(err){document.getElementById('reviews').innerHTML=`<div class="notice error">${e(err.message)}</div>`;}
}
// ACC-UC07 / SRS V2.0 — account management is an authenticated ADMIN operation.
async function adminAccounts(){
  requireRole('ADMIN');
  app.innerHTML=header('QUẢN TRỊ / TÀI KHOẢN','Khóa / Mở khóa tài khoản',
    'Tìm kiếm theo tên, email, số điện thoại, trạng thái và vai trò; tất cả thao tác đều có nhật ký.')+
    `<div class="toolbar"><a class="btn btn-outline" href="#/admin">← Kiểm duyệt tài sản</a><a class="btn btn-outline" href="#/admin/ekyc">Duyệt eKYC</a></div>
    <form id="account-admin-filter" class="panel admin-account-filter">
      ${field('keyword','Tên / Email / SĐT / Mã người dùng')}
      <div class="field"><label for="admin-account-status">Trạng thái</label><select id="admin-account-status" name="status"><option value="">Tất cả</option><option value="ACTIVE">Đang hoạt động</option><option value="PENDING_EKYC">Chờ xác minh</option><option value="UNVERIFIED">Chưa xác minh OTP</option><option value="LOCKED">Đã khóa</option></select></div>
      <div class="field"><label for="admin-account-role">Vai trò</label><select id="admin-account-role" name="role"><option value="">Tất cả</option><option value="BIDDER">Người đấu giá</option><option value="SELLER">Người bán</option><option value="ADMIN">Quản trị viên</option></select></div>
      <button class="btn" type="submit">Tìm kiếm</button>
    </form>
    <section class="panel"><h3>Danh sách người dùng</h3><div id="admin-account-list" aria-live="polite">Đang tải danh sách…</div></section>
    <section class="panel admin-account-action" id="admin-account-action" hidden>
      <h3 id="admin-account-action-title">Xử lý tài khoản</h3><p id="admin-account-action-info" class="muted"></p>
      <form id="admin-account-action-form" class="stack">
        <div class="field"><label for="admin-account-reason">Lý do xử lý (bắt buộc, tối đa 500 ký tự)</label><textarea id="admin-account-reason" name="lyDo" required maxlength="500" rows="3" placeholder="Nhập lý do theo quy định sàn"></textarea></div>
        <div class="btn-group"><button type="submit" class="btn" id="admin-account-commit">Xác nhận</button><button type="button" class="btn btn-outline" id="admin-account-cancel">Hủy thao tác</button></div>
      </form><h3 style="margin-top:20px">Nhật ký xử lý</h3><div id="admin-account-history" class="muted">Đang tải…</div>
    </section>`;
  const list=app.querySelector('#admin-account-list');
  const form=app.querySelector('#account-admin-filter');
  const detail=app.querySelector('#admin-account-action');
  const actionForm=app.querySelector('#admin-account-action-form');
  let selected=null;
  const load=async()=>{
    const d=new FormData(form), params=new URLSearchParams({keyword:String(d.get('keyword')||''),status:String(d.get('status')||''),role:String(d.get('role')||''),size:'50'});
    list.textContent='Đang tải danh sách…';
    try{
      const people=await api('/admin/accounts?'+params.toString(),{auth:true});
      list.innerHTML=people.length?`<div class="table-wrap"><table><thead><tr><th>Mã</th><th>Họ tên</th><th>Email</th><th>Số điện thoại</th><th>Vai trò</th><th>Trạng thái</th><th>Thao tác</th></tr></thead><tbody>
        ${people.map(u=>`<tr><td>#${e(u.MaNguoiDung)}</td><td>${e(u.HoTen||'Chưa cập nhật')}</td><td>${e(u.Email||'—')}</td><td>${e(u.SoDienThoai||'—')}</td><td>${e(u.VaiTroHienThi==='ADMIN'?'Quản trị viên':u.VaiTroHienThi==='SELLER'?'Người bán':u.VaiTroHienThi==='BIDDER'?'Người đấu giá':'Chưa được cấp')}</td><td>${state(u.TrangThaiTaiKhoan)}</td><td>${Number(u.MaNguoiDung)===Number(session.userId)||u.VaiTroHienThi==='ADMIN'?'Không thao tác':`<button class="btn btn-small btn-outline" type="button" data-account-id="${e(u.MaNguoiDung)}" data-account-action="${u.TrangThaiTaiKhoan==='LOCKED'?'unlock':'lock'}">${u.TrangThaiTaiKhoan==='LOCKED'?'Mở khóa':'Khóa'}</button>`}</td></tr>`).join('')}
        </tbody></table></div>`:'<div class="notice">Không tìm thấy tài khoản phù hợp.</div>';
      list.querySelectorAll('[data-account-id]').forEach(btn=>btn.addEventListener('click',async()=>{
        const u=people.find(x=>String(x.MaNguoiDung)===btn.dataset.accountId);
        if(!u)return;
        selected={id:Number(u.MaNguoiDung),action:btn.dataset.accountAction};
        detail.hidden=false;
        app.querySelector('#admin-account-action-title').textContent=(selected.action==='lock'?'Khóa':'Mở khóa')+' tài khoản #'+selected.id;
        app.querySelector('#admin-account-action-info').textContent=`${u.HoTen||'Chưa có họ tên'} · ${u.Email||u.SoDienThoai||'Không có thông tin liên hệ'} · ${statusLabel(u.TrangThaiTaiKhoan)}`;
        app.querySelector('#admin-account-reason').value='';
        detail.scrollIntoView({behavior:'smooth',block:'start'});
        try{
          const history=await api(`/admin/accounts/${selected.id}/history`,{auth:true});
          app.querySelector('#admin-account-history').innerHTML=history.length?history.map(h=>`<p class="small">${e(h.HanhDong==='LOCK'?'Khóa':'Mở khóa')} · ${e(h.TrangThaiTruoc)} → ${e(h.TrangThaiSau)} · ${e(h.LyDo)} · ${formatDate(h.TaoLuc)}</p>`).join(''):'Chưa có lịch sử.';
        }catch(err){app.querySelector('#admin-account-history').textContent=err.message;}
      }));
    }catch(err){list.innerHTML=`<div class="notice error">${e(err.message)}</div>`;}
  };
  form.onsubmit=ev=>{ev.preventDefault();detail.hidden=true;selected=null;load();};
  app.querySelector('#admin-account-cancel').onclick=()=>{detail.hidden=true;selected=null;};
  actionForm.onsubmit=async ev=>{
    ev.preventDefault();
    if(!selected)return;
    const reason=String(new FormData(actionForm).get('lyDo')||'').trim();
    if(!reason || reason.length>500){notify('Vui lòng nhập lý do hợp lệ (1–500 ký tự).',true);return;}
    if(!window.confirm(`Xác nhận ${selected.action==='lock'?'KHÓA':'MỞ KHÓA'} tài khoản #${selected.id}?`))return;
    const button=app.querySelector('#admin-account-commit');button.disabled=true;
    try{
      await api(`/admin/accounts/${selected.id}/${selected.action}`,{method:'POST',auth:true,body:{lyDo:reason}});
      notify(selected.action==='lock'?'Đã khóa tài khoản và thu hồi phiên đăng nhập.':'Đã mở khóa tài khoản.');
      selected=null;detail.hidden=true;await load();
    }catch(err){notify(err.message,true);}finally{button.disabled=false;}
  };
  await load();
}

async function admin(overview=false){
  requireRole('ADMIN');app.innerHTML=header('TRUNG TÂM QUẢN TRỊ',overview?'Tổng quan vận hành':'Kiểm duyệt tài sản',overview?'Theo dõi phiên đấu giá, hồ sơ và các yêu cầu cần xử lý.':'Danh sách yêu cầu niêm yết tài sản đang chờ Ban quản trị thẩm định.')+'<div id="admin-queue" class="loading">Đang tải…</div>';
  if(overview){
    const queue=app.querySelector('#admin-queue');
    queue.insertAdjacentHTML('beforebegin','<div id="hb-overview" class="overview-grid" aria-live="polite"><div class="loading">Đang tải số liệu vận hành…</div></div><div class="overview-heading"><h2 class="queue-heading">Yêu cầu kiểm duyệt tài sản</h2><a class="text-link" href="#/admin/reviews">Xem tất cả</a></div>');
    const mount=app.querySelector('#hb-overview');
    api('/admin/statistics/overview',{auth:true}).then(stats=>{
      if(!mount.isConnected)return;
      const metrics=[['liveAuctionCount','Phiên đang diễn ra','/admin/auctions','gavel'],['productReviewCount','Tài sản chờ duyệt','/admin/reviews','box'],['orderCount','Tổng đơn hàng','/admin/orders','order'],['openDisputeCount','Tranh chấp cần xử lý','/admin/disputes','alert']];
      mount.innerHTML=metrics.map(([key,label,route,icon])=>`<a class="overview-card" href="#${route}"><span>${e(label)}${navigationIcon(icon)}</span><strong>${stats[key]==null?'—':e(Number(stats[key]).toLocaleString('vi-VN'))}</strong></a>`).join('');
    }).catch(err=>{if(mount.isConnected)mount.innerHTML='<div class="notice error">'+e(err.message)+'</div>';});
  }
  try{
    const page=await api('/admin/products/reviews?page=0&size=50',{auth:true});const items=page.content||[];
    document.getElementById('admin-queue').innerHTML=items.length?`<div class="table-wrap"><table><thead><tr><th>Mã yêu cầu</th><th>Tài sản</th><th>Người bán</th><th>Số điện thoại</th><th>Trạng thái</th><th>Thao tác</th></tr></thead><tbody>${items.map(x=>`<tr><td>#${e(x.maYeuCau)}</td><td>${e(x.maTaiSanHienThi||x.maTaiSan)} · ${e(x.tenTaiSan)}</td><td><strong>${e(x.tenNguoiBan||'Chưa cập nhật họ tên')}</strong><div class="small muted">Mã người bán: #${e(x.maNguoiBan)}</div></td><td>${e(x.soDienThoaiNguoiBan||'Chưa cập nhật')}</td><td>${state(x.trangThaiYeuCau)}</td><td><a class="btn btn-small btn-outline" href="#/admin/review/${e(x.maYeuCau)}">Kiểm tra</a></td></tr>`).join('')}</tbody></table></div>`:empty('Không có yêu cầu chờ duyệt','Khi người bán gửi yêu cầu niêm yết tài sản mới, thông tin sẽ xuất hiện tại đây để kiểm duyệt.');
  }catch(err){document.getElementById('admin-queue').innerHTML=`<div class="notice error">${e(err.message)}</div>`;}
}
async function adminDetail(id){
  requireRole('ADMIN');app.innerHTML=header('QUẢN TRỊ / KIỂM DUYỆT',`Yêu cầu #${id}`)+'<div class="loading">Đang tải…</div>';
  const p=await api(`/admin/products/reviews/${encodeURIComponent(id)}`,{auth:true});
  app.innerHTML=`${header('QUẢN TRỊ / THẨM ĐỊNH',p.tenTaiSan||`Yêu cầu #${id}`)}<div class="split"><section class="panel"><span class="eyebrow">TÀI SẢN</span><div class="kv"><span>Mã yêu cầu</span><strong>${e(id)}</strong></div><div class="kv"><span>Mã tài sản</span><strong>${e(p.maTaiSanHienThi||p.maTaiSan)}</strong></div><h3>Thông tin người bán</h3><div class="kv"><span>Họ và tên</span><strong>${e(p.tenNguoiBan||'Chưa cập nhật họ tên')}</strong></div><div class="kv"><span>Số điện thoại</span><strong>${e(p.soDienThoaiNguoiBan||'Chưa cập nhật')}</strong></div><div class="kv"><span>Mã người bán</span><strong>#${e(p.maNguoiBan)}</strong></div><h3>Thông tin yêu cầu</h3><div class="kv"><span>Trạng thái</span>${state(p.trangThaiYeuCau)}</div><div class="kv"><span>Giá khởi điểm</span><strong>${money(p.giaKhoiDiem)}</strong></div><div class="kv"><span>Giá dự trữ</span><strong>${money(p.giaDuTru)}</strong></div><div class="kv"><span>Bước giá</span><strong>${money(p.buocGia)}</strong></div><h3>Mô tả</h3><p class="lede">${e(p.moTa||'—')}</p><div class="table-wrap"><table><thead><tr><th>Tệp</th><th>Loại</th><th>Thao tác</th></tr></thead><tbody>${(p.tepTin||[]).map(f=>`<tr><td>${e(f.tenTepGoc)}</td><td>${e(f.loaiTep)}</td><td><button class="btn btn-small btn-outline" data-adminfile="${e(f.maTepTaiSan)}">Tải xem</button></td></tr>`).join('')||'<tr><td colspan="3">Không có tệp.</td></tr>'}</tbody></table></div></section><section class="panel"><span class="eyebrow">QUYẾT ĐỊNH</span><h3>Xử lý yêu cầu</h3><p class="muted small">ADMIN phải kiểm tra ảnh và hồ sơ trước khi phê duyệt. Với giấy tờ giả lập, kết quả chỉ phục vụ demo.</p><form id="admin-decision" class="stack"><div class="field"><label for="admin-note">Ghi chú / lý do xử lý</label><textarea id="admin-note" name="note" required></textarea></div><div class="field"><label><input id="admin-checked" type="checkbox" style="width:auto;margin-right:9px"> Tôi đã kiểm tra hồ sơ đính kèm</label></div><div class="btn-group"><button type="button" class="btn" id="approve">Phê duyệt</button><button type="button" class="btn btn-muted" id="supplement">Yêu cầu bổ sung</button><button type="button" class="btn btn-danger" id="reject">Từ chối</button></div></form><h3>Lịch sử</h3><div>${(p.lichSu||[]).map(h=>`<p class="small muted">${e(h.maHanhDong)} · ${formatDate(h.taoLuc)} · ${e(h.noiDung)}</p>`).join('')||'Chưa có sự kiện.'}</div></section></div>`;
  document.querySelectorAll('[data-adminfile]').forEach(btn=>btn.addEventListener('click',()=>downloadFile(`/admin/products/reviews/${id}/files/${btn.dataset.adminfile}/download`)));
  for(const action of ['approve','supplement','reject']) {
    document.getElementById(action).addEventListener('click',async()=>{
      const note=document.getElementById('admin-note').value.trim();
      const checked=document.getElementById('admin-checked').checked;
      if(!note){notify('Cần nhập ghi chú/lý do.',true);return;}
      if(action==='approve'&&!checked){notify('Bạn phải kiểm tra hồ sơ trước khi duyệt.',true);return;}
      const body=action==='approve'?{ghiChu:note,daKiemTraHoSo:true}:{lyDo:note};
      try{await api(`/admin/products/reviews/${id}/${action}`,{auth:true,method:'POST',body});notify('Đã cập nhật yêu cầu.');location.hash='#/admin/reviews';}catch(err){notify(err.message,true);}
    });
  }
}
async function adminEkycQueue(){
  requireRole('ADMIN');app.innerHTML=header('QUẢN TRỊ / TÀI KHOẢN','Duyệt xác minh danh tính (eKYC)','Chỉ hồ sơ đã nộp đầy đủ mới xuất hiện trong hàng đợi.')+'<div id="admin-ekyc-queue" class="loading">Đang tải…</div>';
  try{
    const page=await api('/admin/ekyc?page=0&size=50',{auth:true});const items=page.content||[];
    document.getElementById('admin-ekyc-queue').innerHTML=items.length
      ? `<div class="table-wrap"><table><thead><tr><th>Mã eKYC</th><th>Mã người dùng</th><th>Ảnh CCCD</th><th>Ảnh khuôn mặt</th><th>Ngày nộp</th><th></th></tr></thead><tbody>${items.map(x=>`<tr><td>#${e(x.maEkyc)}</td><td>#${e(x.maNguoiDung)}</td><td>${x.daDuHaiMat?'Đủ':'Thiếu'}</td><td>${x.coAnhKhuonMat?'Có':'Không'}</td><td>${formatDate(x.ngayTao)}</td><td><a class="btn btn-small btn-outline" href="#/admin/ekyc/${e(x.maEkyc)}">Xem hồ sơ</a></td></tr>`).join('')}</tbody></table></div>`
      : empty('Không có hồ sơ chờ duyệt','Hồ sơ mới sẽ xuất hiện sau khi người dùng hoàn thành eKYC.');
  }catch(err){document.getElementById('admin-ekyc-queue').innerHTML=`<div class="notice error">${e(err.message)}</div>`;}
}
async function protectedImage(path){
  const response=await fetch(ROOT+path,{headers:{Authorization:`Bearer ${session.token}`},cache:'no-store'});
  if(!response.ok)throw new Error(`Không tải được ảnh hồ sơ (HTTP ${response.status})`);
  return URL.createObjectURL(await response.blob());
}
async function adminEkycDetail(id){
  requireRole('ADMIN');app.innerHTML=header('QUẢN TRỊ / TÀI KHOẢN',`Hồ sơ eKYC #${id}`)+'<div class="loading">Đang tải hồ sơ…</div>';
  const d=await api(`/admin/ekyc/${encodeURIComponent(id)}`,{auth:true});
  const images={};
  for(const side of ['front','back','face']){
    try{images[side]=await protectedImage(`/admin/ekyc/${id}/files/${side}`);}catch{images[side]=null;}
  }
  const masked=d.soCccd?`••••••••${String(d.soCccd).slice(-4)}`:'Chưa có';
  app.innerHTML=`${header('QUẢN TRỊ / XÉT DUYỆT',`Hồ sơ eKYC #${id}`)}
    <div class="split"><section class="panel"><h2>Thông tin hồ sơ</h2>
      <div class="kv"><span>Người dùng</span><strong>#${e(d.maNguoiDung)}</strong></div>
      <div class="kv"><span>Trạng thái</span>${state(d.trangThai)}</div>
      <div class="kv"><span>CCCD</span><strong>${e(masked)}</strong></div>
      <div class="kv"><span>Điểm khớp khuôn mặt</span><strong>${e(d.diemKhopKhuonMat??'—')}</strong></div>
      <div class="kv"><span>Ngày nộp</span><strong>${formatDate(d.ngayTao)}</strong></div>
      <div class="kv"><span>Lý do từ chối trước đó</span><strong>${e(d.lyDoTuChoi||'—')}</strong></div>
      <a href="#/admin/ekyc" class="btn btn-outline">Danh sách chờ duyệt</a>
    </section><section class="panel"><h2>Giấy tờ & Ảnh xác thực</h2>
      <div class="grid">${['front','back','face'].map(side=>`<div><strong>${side==='front'?'CCCD mặt trước':side==='back'?'CCCD mặt sau':'Ảnh khuôn mặt'}</strong>${images[side]?`<img src="${images[side]}" alt="${side}" style="width:100%;max-height:260px;object-fit:contain;border:1px solid var(--line);border-radius:10px;margin-top:8px">`:'<div class="empty">Không tải được ảnh.</div>'}</div>`).join('')}</div>
    </section></div>
    <section class="panel" style="margin-top:18px"><h2>Quyết định xét duyệt</h2><form id="admin-ekyc-decision" class="stack">
      <div class="field"><label for="ekyc-reject-reason">Ghi chú / Lý do từ chối (Bắt buộc nhập tối thiểu 10 ký tự nếu từ chối)</label><textarea id="ekyc-reject-reason" name="lyDo" maxlength="500"></textarea></div>
      <div class="btn-group"><button id="approve-ekyc" type="button" class="btn">Phê duyệt eKYC</button><button id="reject-ekyc" type="button" class="btn btn-danger">Từ chối</button></div>
    </form></section>`;
  document.getElementById('approve-ekyc').addEventListener('click',async()=>{
    if(!window.confirm('Phê duyệt hồ sơ? Tài khoản sẽ được kích hoạt và mở quyền tham gia đấu giá, đăng bán tài sản.'))return;
    try{await api(`/admin/ekyc/${id}/approve`,{method:'POST',auth:true});notify('Đã duyệt hồ sơ xác minh danh tính và kích hoạt các quyền tham gia sàn.');location.hash='#/admin/ekyc';render();}
    catch(err){notify(err.message,true);}
  });
  document.getElementById('reject-ekyc').addEventListener('click',async()=>{
    const reason=val(document.getElementById('admin-ekyc-decision'),'lyDo');
    if(reason.length<10){notify('Lý do từ chối phải có ít nhất 10 ký tự.',true);return;}
    if(!window.confirm('Từ chối hồ sơ eKYC này?'))return;
    try{await api(`/admin/ekyc/${id}/reject`,{method:'POST',auth:true,body:{lyDo:reason}});notify('Đã từ chối hồ sơ eKYC.');location.hash='#/admin/ekyc';render();}
    catch(err){notify(err.message,true);}
  });
}

function notFound(){
  app.innerHTML=header('HUEBID','Không tìm thấy trang')+
    '<p class="muted">Trang bạn tìm không có trong website HueBid.</p><a href="#/" class="btn">Về trang chủ</a>';
}
async function render(){
  const cycle=++renderCycle;
  if(activeCommerce){activeCommerce.dispose();activeCommerce=null;}
  const parts=decodeURIComponent((location.hash||'#/').slice(1)).split('/').filter(Boolean);
  const path='/' + parts.join('/');updateShell(path);setActive(path);authLabel();
  try{
    if(parts.length===0){await home();return;}
    if(parts[0]==='auctions'&&!parts[1]){await home(false);return;}
    if(parts[0]==='account'){setLoading();await accountPage();return;}
    if(parts[0]==='product'&&parts[1]){setLoading();await detail(parts[1]);return;}
    if(parts[0]==='login'){login();return;}
    if(parts[0]==='forgot-password'){forgotPassword();return;}
    if(parts[0]==='register'){register();return;}
    if(parts[0]==='ekyc'){setLoading();await ekycPage();return;}
    if(parts[0]==='seller'&&parts[1]==='new'){await newProduct();return;}
    if(parts[0]==='seller'&&parts[1]==='product'&&parts[2]){setLoading();await sellerProduct(parts[2]);return;}
    if(parts[0]==='seller'&&parts[1]==='reviews'){setLoading();await sellerReviews();return;}
    if(parts[0]==='seller'){setLoading();await seller();return;}
    const isCommerce=['auctions','wallet','orders','notifications','search'].includes(parts[0])||
      (parts[0]==='admin'&&['auctions','finance','orders','statistics','disputes'].includes(parts[1]));
    if(isCommerce){
      const view=document.createElement('section');view.className='hb-commerce';
      app.replaceChildren(view);
      const module=createCommerce(view,{
        getToken:()=>session.token,
        getUserId:()=>session.userId,
        getRoles:()=>session.roles,
        notify,
        authExpired:()=>{session.token=null;session.userId=null;session.roles=[];session.email=null;session.remember=false;session.expiresAt=null;saveSharedAuth();authLabel();},
        navigate:route=>{location.hash='#'+route;}
      });
      activeCommerce=module;
      await module.show(parts);
      return;
    }
    if(parts[0]==='admin'&&parts[1]==='accounts'){setLoading();await adminAccounts();return;}
    if(parts[0]==='admin'&&parts[1]==='ekyc'&&parts[2]){setLoading();await adminEkycDetail(parts[2]);return;}
    if(parts[0]==='admin'&&parts[1]==='ekyc'){setLoading();await adminEkycQueue();return;}
    if(parts[0]==='admin'&&parts[1]==='review'&&parts[2]){setLoading();await adminDetail(parts[2]);return;}
    if(parts[0]==='admin'){setLoading();await admin(!parts[1]);return;}
    notFound();
  }catch(err){
    if(cycle!==renderCycle)return;
    app.innerHTML=`${header('HUEBID','Không thể mở chức năng')}<div class="notice error">${e(err.message)}</div><a href="#/" class="btn btn-outline">Về trang chủ</a>`;
  }
}
document.querySelector('.skip-link').addEventListener('click',event=>{event.preventDefault();app.focus();});
window.addEventListener('hashchange',render);
document.getElementById('auth-button').addEventListener('click',()=>{
  if(session.token){session.token=null;session.userId=null;session.roles=[];session.email=null;session.remember=false;session.expiresAt=null;saveSharedAuth();notify('Đã đăng xuất khỏi giao diện. JWT chưa được thu hồi trên máy chủ.');location.hash='#/';render();}
  else{location.hash='#/login';}
});
render();
