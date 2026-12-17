/** HueBid Unified UI · commerce module (AUC/PAY/ORD/SNS).
 * Reuses the current integrated API endpoints. No additional login or second page shell.
 * Each SPA route receives its own instance so stale requests cannot overwrite a new view.
 */
export function createCommerce(view, host) {
  const API='/api/v1';
  let page='auctions', detailId=null, streamAbort=null, disposed=false, walletPollTimer=null, auctionClockTimer=null, auctionClockRefreshTimer=null, auctionLiveRefreshTimer=null, auctionLivePollTimer=null, activeTopup=null;
  const esc=v=>String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  const money=v=>new Intl.NumberFormat('vi-VN').format(Number(v||0))+' ₫';
  const stamp=v=>v?new Date(/[zZ]|[+-]\d\d:\d\d$/.test(String(v))?v:String(v)+'Z').toLocaleString('vi-VN'):'—';
  const STATUS_LABELS={
    ACTIVE:'Đang hoạt động',INACTIVE:'Ngừng hoạt động',PENDING_EKYC:'Chờ xác minh danh tính',
    UNVERIFIED:'Chưa xác minh',LOCKED:'Đã khóa',DRAFT:'Bản nháp',
    PENDING_REVIEW:'Chờ kiểm duyệt',APPROVED:'Đã phê duyệt',REJECTED:'Bị từ chối',
    EKYC_REVIEWING:'Đang chờ duyệt',UPCOMING:'Sắp diễn ra',ONGOING:'Đang diễn ra',
    PAUSED:'Đang tạm dừng',ENDED:'Đã kết thúc',CANCELED:'Đã hủy',CANCELLED:'Đã hủy',
    PENDING:'Đang chờ xử lý',SUCCESS:'Thành công',FAILED:'Thất bại',EXPIRED:'Đã hết hạn',
    REVIEW:'Chờ đối soát',PAID:'Đã thanh toán',UNPAID:'Chưa thanh toán',
    CONFIRMED:'Đã xác nhận',PROCESSING:'Đang xử lý',SHIPPED:'Đang vận chuyển',
    DELIVERED:'Đã giao hàng',COMPLETED:'Hoàn tất',OPEN:'Đang mở',CLOSED:'Đã đóng',
    VERIFIED:'Đã xác minh',CANCELLED:'Đã hủy',FORFEITED:'Đã tịch thu tiền cọc',
    TOPUP:'Nạp tiền',DEPOSIT_HOLD:'Khóa tiền cọc',DEPOSIT_RELEASE:'Hoàn tiền cọc',
    ORDER_PAYMENT:'Thanh toán đơn hàng',REFUND:'Hoàn tiền',RELEASED:'Đã hoàn trả',
    APPLIED_TO_ORDER:'Đã chuyển vào thanh toán đơn hàng',ELIGIBLE:'Đủ điều kiện',
    INELIGIBLE:'Chưa đủ điều kiện',EXHAUSTED:'Đã dùng hết hạn mức',REFUNDED:'Đã hoàn tiền',
    DISPUTED:'Đang tranh chấp',RESOLVED:'Đã xử lý',CREATED:'Mới tạo',
    CHUA_NHAN_HANG:'Chưa nhận được hàng',SAI_MO_TA:'Tài sản không đúng mô tả',VAN_CHUYEN:'Sự cố vận chuyển',KHAC:'Khác',
    PENDING_SETTLEMENT:'Chờ đối soát',VERIFYING:'Đang xác minh',NEED_INFO:'Chờ bổ sung',
    INTERNAL:'Ví HueBid',BANK_TRANSFER:'Chuyển khoản ngân hàng',VNPAY:'VNPay',MOMO:'MoMo',QR:'Chuyển khoản QR',
    ORDER:'Đơn hàng',AUCTION:'Đấu giá',
    OUTBID:'Bị vượt giá',RESULT:'Kết quả',PAYMENT:'Thanh toán'
  };
  const displayValue=v=>{
    if(typeof v!=='string')return v??'—';
    const key=v.trim().toUpperCase();
    return STATUS_LABELS[key]||(key?key.replaceAll('_',' ').toLocaleLowerCase('vi'):'—');
  };
  const categoryPrefixLabel=prefix=>prefix?`Nhóm mã ${esc(prefix)}xxx`:'Danh mục cũ';
  const notice=(message,bad=false)=>{if(!disposed)host.notify(message,bad);};
  const header=(name,sub='')=>`<div class="section-head"><div><h2>${esc(name)}</h2><p class="muted">${esc(sub)}</p></div></div>`;
  const pair=(label,value)=>`<p><span class="muted">${esc(label)}</span> · <b>${esc(displayValue(value))}</b></p>`;
  const input=(name,title,type='text',required=true)=>`<div class="field"><label>${esc(title)}</label><input name="${esc(name)}" type="${esc(type)}" ${required?'required':''}></div>`;
  async function request(path,{method='GET',body,auth=true,key}={}){
    const headers={Accept:'application/json'};
    if(auth){
      const token=host.getToken();
      if(!token)throw Error('Hãy đăng nhập để sử dụng chức năng này.');
      headers.Authorization='Bearer '+token;
    }
    const multipart=body instanceof FormData;
    if(body!==undefined&&!multipart)headers['Content-Type']='application/json';
    if(key)headers['Idempotency-Key']=key;
    const response=await fetch(API+path,{method,headers,
      body:body===undefined?undefined:(multipart?body:JSON.stringify(body)),cache:'no-store'});
    const txt=await response.text();let j;
    try{j=txt?JSON.parse(txt):{};}catch{j={message:txt.slice(0,250)};}
    if(response.status===401&&auth)host.authExpired();
    if(!response.ok||j.success===false)throw Error(j.message||`HTTP ${response.status}`);
    return Object.prototype.hasOwnProperty.call(j,'data')?j.data:j;
  }
  const uuid=()=>crypto.randomUUID();
  function formdata(form){const d=new FormData(form),o={};for(const [k,v] of d)o[k]=v;return o;}
  async function send(path,method,body,key){try{
    const res=await request(path,{method,body,key});if(disposed)return res;
    notice('Thao tác thành công');await render();return res;
  }catch(err){notice(err.message,true);}}
  function table(items,fields){
    const rows=Array.isArray(items)?items:(items?.content||[]);
    if(!rows.length)return '<div class="empty">Không có dữ liệu.</div>';
    return `<div class="scroll"><table class="table"><thead><tr>${fields.map(([key,label])=>`<th>${esc(label)}</th>`).join('')}</tr></thead><tbody>${rows.map(r=>`<tr>${fields.map(([key])=>`<td>${esc(displayValue(r[key]))}</td>`).join('')}</tr>`).join('')}</tbody></table></div>`;
  }
async function auctions(){let data=await request('/auctions?size=30',{auth:false});if(disposed)return;
 view.innerHTML=header('Các phiên đấu giá','Chỉ phiên từ sản phẩm đã được phê duyệt.')+'<div class="actionbar"><a href="#/" class="minor">Xem tài sản</a></div>'+`<div class="cards">${(Array.isArray(data)?data:(data.content||[])).map(a=>`<article class="tile"><span class="pill">${esc(displayValue(a.TrangThai))}</span><h3>${esc(a.TenTaiSan)}</h3>${pair('Giá hiện tại',money(a.GiaHienTai))}${pair('Bước giá',money(a.BuocGia))}${pair('Kết thúc',stamp(a.ThoiGianKetThucHienTai))}<button class="action" data-session="${a.MaPhien}">Vào phiên #${a.MaPhien}</button></article>`).join('')||'<div class="empty">Chưa có phiên công khai. ADMIN có thể tạo từ yêu cầu PRD đã duyệt.</div>'}</div>`;
 view.querySelectorAll('[data-session]').forEach(b=>b.onclick=()=>host.navigate(`/auctions/${Number(b.dataset.session)}`));
}
async function auctionDetail(id){
 streamAbort?.abort();streamAbort=null;clearInterval(auctionClockTimer);auctionClockTimer=null;clearTimeout(auctionClockRefreshTimer);auctionClockRefreshTimer=null;clearTimeout(auctionLiveRefreshTimer);auctionLiveRefreshTimer=null;clearInterval(auctionLivePollTimer);auctionLivePollTimer=null;
 const a=await request(`/auctions/${id}`,{auth:false});
 const [bids,product,registration]=await Promise.all([
   request(`/auctions/${id}/bids?size=20`,{auth:false}).catch(()=>[]),
   a.MaTaiSan?request(`/products/${Number(a.MaTaiSan)}`,{auth:false}).catch(()=>null):Promise.resolve(null),
   host.getToken()?request(`/auctions/${id}/my-registration`).catch(()=>null):Promise.resolve(null)
 ]);
 if(disposed)return;
 const eligible=registration?.TrangThaiDieuKien==='ELIGIBLE'&&registration?.TrangThaiCoc==='ACTIVE';
 const isAssetOwner=registration?.LaChuTaiSan===true;
 const hasRegistration=registration?.DaDangKy===true;
 const hasBidRole=host.getRoles().includes('BIDDER')||host.getRoles().includes('ADMIN');
 const status=String(a.TrangThai||'UPCOMING').toUpperCase();
 const endReasonLabel={
   SOLD:'Đã xác định người thắng theo giá cao nhất hợp lệ.',
   NO_VALID_BID:'Không có lượt trả giá hợp lệ; không xác định người thắng.',
   RESERVE_NOT_MET:'Giá cao nhất chưa đạt giá dự trữ; không xác định người thắng.',
   ADMIN_CANCELED:'Phiên bị quản trị viên hủy; tiền cọc được xử lý theo quy định.'
 };
 const statusInfo={
   UPCOMING:{label:'Sắp diễn ra',css:'upcoming',clock:'BẮT ĐẦU SAU'},
   ONGOING:{label:'Đang diễn ra',css:'live',clock:'THỜI GIAN CÒN LẠI'},
   PAUSED:{label:'Đang tạm dừng',css:'paused',clock:'PHIÊN TẠM DỪNG'},
   ENDED:{label:'Đã kết thúc',css:'ended',clock:'PHIÊN ĐÃ KẾT THÚC'},
   CANCELED:{label:'Đã hủy',css:'canceled',clock:'PHIÊN ĐÃ HỦY'}
 }[status]||{label:status,css:'upcoming',clock:'TRẠNG THÁI PHIÊN'};
 const startTime=a.ThoiGianBatDau;
 const endTime=a.ThoiGianKetThucHienTai;
 // API timestamps without an offset are UTC values from the database.
 const parseAuctionTime=value=>{
   if(!value)return NaN;
   const text=String(value).trim();
   const normalized=/[zZ]|[+-]\d\d:\d\d$/.test(text)?text:text+'Z';
   return new Date(normalized).getTime();
 };
 const startMs=parseAuctionTime(startTime);
 const endMs=parseAuctionTime(endTime);
 const serverNowMs=parseAuctionTime(a.ServerNow);
 const serverOffsetMs=Number.isFinite(serverNowMs)?serverNowMs-Date.now():0;
 const nowMs=Date.now()+serverOffsetMs;
 const targetMs=status==='UPCOMING'?startMs:endMs;
 // Never expose bid controls before the start instant or after the end instant.
 const isTimeOpen=status==='ONGOING'&&Number.isFinite(startMs)&&startMs<=nowMs&&Number.isFinite(endMs)&&endMs>nowMs;
 const canRegister=host.getToken()&&hasBidRole&&['UPCOMING','ONGOING'].includes(status)&&!hasRegistration&&!isAssetOwner;
 const images=(product?.tepCongKhai||[]).filter(f=>String(f.loaiTep).toUpperCase()==='IMAGE'&&f.maTepTaiSan)
   .map(f=>({id:Number(f.maTepTaiSan),mime:f.loaiMime||'image/jpeg'}));
 let galleryIndex=0;
 const imageUrl=f=>`${API}/products/${Number(a.MaTaiSan)}/files/${f.id}`;
 const gallery=images.length
   ? `<div class="hb-auction-gallery" aria-label="Hình ảnh tài sản">
        <img id="auction-gallery-image" src="${esc(imageUrl(images[0]))}" alt="${esc(a.TenTaiSan)}" loading="eager">
        ${images.length>1?`<button type="button" class="hb-gallery-arrow prev" id="gallery-prev" aria-label="Ảnh trước">‹</button><button type="button" class="hb-gallery-arrow next" id="gallery-next" aria-label="Ảnh tiếp theo">›</button><div class="hb-gallery-dots">${images.map((_,i)=>`<button type="button" class="hb-gallery-dot ${i===0?'active':''}" data-gallery-index="${i}" aria-label="Ảnh ${i+1}"></button>`).join('')}</div>`:''}
      </div>`
   : `<div class="hb-auction-gallery hb-gallery-empty"><div class="hb-gallery-empty-mark">H</div><strong>${esc(a.TenTaiSan)}</strong><span>Chưa có hình ảnh công khai cho tài sản này.</span></div>`;
 const history=Array.isArray(bids)?bids:[];
 let currentPrice=Number(a.GiaHienTai||0);
 let stepMultiplier=1;
 const renderBidRows=(rows,offset=0)=>rows.map((b,i)=>{
   const round=Number(b.ThuTuLuot)||offset+i+1;
   return `<div class="hb-bid-row ${offset+i===0?'top':''}">
      <div class="hb-bid-value"><strong>${money(b.GiaDat)}</strong><small>${esc(stamp(b.ThoiGianDat))}</small></div>
      <div class="hb-bid-round">Vòng ${String(round).padStart(2,'0')}</div>
      <div class="hb-bid-user">${esc(b.NguoiDatGiaHienThi||'Người tham gia')}</div>
    </div>`;
 }).join('');
 const historyHtml=history.length
   ?`<div id="auction-history-list" class="hb-bid-history">${renderBidRows(history)}</div>`
   :'<div id="auction-history-list" class="empty">Chưa có lượt trả giá hợp lệ. Hãy là người đầu tiên khi phiên bắt đầu.</div>';
 const registrationHtml=!host.getToken()
   ? `<div class="note">Đăng nhập và xác thực eKYC để đăng ký tham gia, khóa tiền cọc và đặt giá. <a class="action-link" href="#/login">Đăng nhập</a></div>`
   : isAssetOwner
     ? `<div class="note">Bạn là chủ sở hữu tài sản này. Theo quy tắc đấu giá, người bán không được đăng ký hoặc tự đặt giá tài sản của mình.</div>`
     : !hasBidRole
       ? `<div class="note">Tài khoản cần được cấp quyền tham gia đấu giá và được duyệt eKYC để tham gia phiên.</div>`
       : eligible
       ? `<div class="hb-registration-ok"><span>✓</span><div><strong>Đã đăng ký và khóa cọc</strong><small>Khoản cọc đang hoạt động. Bạn đủ điều kiện đặt giá khi phiên bắt đầu.</small></div></div>`
       : hasRegistration
         ? `<div class="note">Đăng ký hiện chưa đủ điều kiện hoặc khoản cọc không còn ACTIVE. Vui lòng kiểm tra Ví & cọc.</div>`
         : canRegister
           ? `<button id="register" class="hb-secondary-cta" type="button">Đăng ký và khóa cọc · ${money(a.TienCocApDung)}</button>`
           : '';
 let bidPanel='';
 if(status==='ONGOING'&&isTimeOpen&&eligible&&!isAssetOwner){
   const ownAuto=await request(`/auctions/${id}/auto-bid/me`).catch(()=>null);
   if(disposed)return;
   bidPanel=`<div class="hb-current-price"><span>Giá hiện tại</span><strong id="auction-current-price">${money(a.GiaHienTai)}</strong></div>
     <div class="hb-bid-calculator">
       <div class="hb-step-info"><span>Bước giá</span><strong>${money(a.BuocGia)}</strong></div>
       <span class="hb-multiply">×</span>
       <div class="hb-stepper"><button type="button" id="step-minus" aria-label="Giảm số bước">−</button><output id="step-count">1</output><button type="button" id="step-plus" aria-label="Tăng số bước">+</button></div>
       <span class="hb-equals">=</span>
       <div class="hb-suggested"><small>Giá đặt đề xuất</small><strong id="suggested-price">${money(Number(a.GiaHienTai)+Number(a.BuocGia))}</strong></div>
     </div>
     <div class="hb-deposit-line"><span>◈ Tiền cọc: <strong>${money(a.TienCocApDung)}</strong></span><small>Giá tối đa Auto-bid chỉ hiển thị với bạn.</small></div>
     <button type="button" class="hb-primary-cta" id="place-bid">⚒ Trả giá ${money(Number(a.GiaHienTai)+Number(a.BuocGia))}</button>
     <form id="auto-form" class="hb-auto-form">
       <div><strong>Đặt giá tự động</strong><small>Hệ thống tự cạnh tranh theo bước giá, không vượt mức tối đa bạn đặt.</small></div>
       <div class="hb-auto-input"><input name="giaToiDa" type="number" min="${Number(a.GiaHienTai)+Number(a.BuocGia)}" step="1" required inputmode="numeric" placeholder="Mức giá tối đa" value="${ownAuto?.TrangThai==='ACTIVE'?esc(ownAuto.GiaToiDa):''}"><button type="submit" class="hb-secondary-cta">${ownAuto?.TrangThai==='ACTIVE'?'Cập nhật Auto-bid':'Bật Auto-bid'}</button></div>
       ${ownAuto?.TrangThai==='ACTIVE'?`<div class="hb-auto-active"><span>Đang hoạt động · Mức tối đa của bạn: <strong>${money(ownAuto.GiaToiDa)}</strong></span><button type="button" id="cancel-auto" class="minor" ${targetMs-nowMs<=30000?'disabled title="Không thể hủy trong 30 giây cuối"':''}>Hủy Auto-bid</button></div>`:ownAuto?.TrangThai==='EXHAUSTED'?`<div class="hb-auto-active"><span>Auto-bid đã dùng hết mức tối đa. Bạn có thể tăng giới hạn để tiếp tục.</span></div>`:''}
     </form>`;
 }else if(status==='UPCOMING'){
   bidPanel=`<div class="hb-state-message"><strong>Phiên chưa bắt đầu</strong><p>Hệ thống sẽ tự động mở phiên khi đến giờ bắt đầu. Bạn có thể đăng ký và khóa cọc trước.</p></div>${registrationHtml}`;
 }else if(status==='ONGOING'&&isTimeOpen&&isAssetOwner){
   bidPanel=`<div class="hb-state-message"><strong>Bạn là chủ sở hữu tài sản</strong><p>Người bán không được đăng ký hoặc tự đặt giá tài sản của mình. Hãy sử dụng tài khoản khác có quyền tham gia đấu giá, không phải tài khoản của chủ sở hữu.</p></div>`;
 }else if(status==='ONGOING'&&!isTimeOpen){
   const beforeStart=Number.isFinite(startMs)&&nowMs<startMs;
   bidPanel=beforeStart
     ?`<div class="hb-state-message"><strong>Phiên chưa đến giờ bắt đầu</strong><p>Hệ thống sẽ chỉ tiếp nhận lượt đặt giá khi đến thời gian bắt đầu theo lịch.</p></div>${registrationHtml}`
     :`<div class="hb-state-message"><strong>Đang chờ hệ thống chốt phiên</strong><p>Thời gian kết thúc đã đến. Hệ thống đang kiểm tra kết quả và khóa lượt đặt giá mới.</p></div>`;
 }else if(status==='ONGOING'&&!eligible){
   bidPanel=`<div class="hb-state-message"><strong>Bạn chưa đủ điều kiện đặt giá</strong><p>Chỉ người tham gia đấu giá đã được duyệt eKYC, đăng ký phiên và có khoản cọc đang hoạt động mới được trả giá.</p></div>${registrationHtml}`;
 }else if(status==='PAUSED'){
   bidPanel=`<div class="hb-state-message paused"><strong>Phiên đang tạm dừng</strong><p>Chức năng đặt giá và trả giá tự động đang bị khóa. Thời gian sẽ tiếp tục khi quản trị viên mở lại phiên.</p></div>`;
 }else if(status==='ENDED'){
   bidPanel=`<div class="hb-state-message"><strong>${a.CoNguoiThang?'Phiên đã có kết quả':'Phiên kết thúc không có người thắng'}</strong><p>${esc(endReasonLabel[a.LyDoKetThuc]||'Đã kết thúc theo thời gian quy định.')}</p></div>`;
 }else if(status==='CANCELED'){
   bidPanel=`<div class="hb-state-message"><strong>Phiên đã bị hủy</strong><p>${esc(endReasonLabel[a.LyDoKetThuc]||'Không tiếp nhận lượt đặt giá mới. Tiền cọc được xử lý theo quy định của hệ thống.')}</p></div>`;
 }
 page='auction-detail';detailId=id;
 view.innerHTML=header('Phòng đấu giá',`Mã phiên #${id} · Theo dõi diễn biến và trả giá trực tiếp.`)+`
   <div class="hb-auction-layout">
     <section class="hb-auction-showcase">
       <div class="hb-auction-heading">
         <span id="auction-live-indicator" class="hb-auction-live-indicator" aria-live="polite">Đang kết nối thời gian thực</span>
         <div class="hb-auction-status ${statusInfo.css}"><span class="hb-status-dot"></span>${esc(statusInfo.label)}</div>
         <span class="hb-session-code">MÃ PHIÊN <strong>#${id}</strong></span>
       </div>
       <h1>${esc(a.TenTaiSan||'Tài sản đấu giá')}</h1>
       <p class="hb-auction-description">${esc(a.MoTa||product?.moTa||'Tài sản đã được quản trị viên phê duyệt và công khai trên sàn HueBid.')}</p>
       <div class="hb-auction-facts">
         <div><span>⌁</span><label>Bước giá</label><strong>${money(a.BuocGia)}</strong></div>
         <i></i><div><span>▤</span><label>Tiền cọc</label><strong>${money(a.TienCocApDung)}</strong></div>
         <i></i><div><span>♙</span><label>Lượt trả giá</label><strong id="auction-bid-count">${esc(a.SoLuotGia??history.length)}</strong></div>
       </div>
       <div class="hb-countdown ${statusInfo.css}" id="auction-countdown"
            data-status="${esc(status)}" data-start="${esc(startTime||'')}" data-end="${esc(endTime||'')}">
         <span id="clock-label">${esc(statusInfo.clock)}</span>
         <div class="hb-countdown-digits"><strong id="clock-hours">00</strong><b>:</b><strong id="clock-minutes">00</strong><b>:</b><strong id="clock-seconds">00</strong></div>
         <div class="hb-countdown-labels"><small>Giờ</small><small>Phút</small><small>Giây</small></div>
       </div>
       ${gallery}
       <div class="hb-auction-time-meta"><span>Bắt đầu: <strong id="auction-start-stamp">${esc(stamp(startTime))}</strong></span><span>Kết thúc: <strong id="auction-end-stamp">${esc(stamp(endTime))}</strong></span></div>
     </section>
     <aside class="hb-auction-side">
       ${host.getToken()&&hasBidRole?'<div id="auction-my-leading" class="hb-auc-personal" aria-live="polite">Đang kiểm tra trạng thái trả giá của bạn…</div>':''}
       <section class="panel hb-history-panel"><div class="hb-panel-heading"><h3>◷ Lịch sử lượt giá</h3><span id="auction-history-total">${esc(a.SoLuotGia??history.length)} lượt giá</span><button type="button" class="minor" id="view-all-bids" ${Number(a.SoLuotGia??history.length)<=20?'hidden':''}>Xem tất cả →</button></div>${historyHtml}<p class="muted hb-history-note">Thông tin người đấu giá đã được ẩn một phần để bảo vệ quyền riêng tư.</p></section>
       <section class="panel hb-bid-panel"><div class="hb-panel-heading"><h3>⌑ Diễn biến trả giá</h3><button type="button" class="minor" id="refresh">Làm mới</button></div>${bidPanel}</section>
     </aside>
   </div>`;

 let lastPersonalLead=null;
 const updatePersonalBidStatus=async()=>{
   const badge=view.querySelector('#auction-my-leading');
   if(!badge)return;
   try{
     const personal=await request(`/auctions/${id}/my-status`);
     if(disposed||!badge.isConnected)return;
     if(status==='ENDED'){
       badge.textContent=personal.dangDanDau?'Bạn đã thắng đấu giá. Xem đơn hàng để thanh toán.':
         personal.daDatGia?'Phiên đã kết thúc. Bạn không phải người trúng đấu giá.':'Phiên đã kết thúc.';
       badge.className='hb-auc-personal'+(personal.dangDanDau?' leading':'');
     }else if(status==='CANCELED'){
       badge.textContent='Phiên đã hủy; tiền cọc được giải phóng theo quy định.';
       badge.className='hb-auc-personal';
     }else if(personal.dangDanDau){
       badge.textContent='Bạn đang dẫn đầu phiên đấu giá.';badge.className='hb-auc-personal leading';
     }else if(personal.daDatGia){
       badge.textContent='Bạn đã bị vượt giá. Bạn có thể tiếp tục trả giá khi phiên còn mở.';
       badge.className='hb-auc-personal outbid';
       if(lastPersonalLead===true)notice('Bạn vừa bị vượt giá trong phiên #'+id+'.');
     }else{
       badge.textContent='Bạn chưa có lượt đặt giá hợp lệ trong phiên này.';badge.className='hb-auc-personal';
     }
     lastPersonalLead=personal.dangDanDau;
   }catch(err){if(!disposed&&badge.isConnected)badge.textContent='Chưa tải được trạng thái cá nhân.';}
 };
 updatePersonalBidStatus();
 const liveIndicator=view.querySelector('#auction-live-indicator');
 const updateLiveIndicator=(state)=>{if(liveIndicator?.isConnected){liveIndicator.textContent=state;liveIndicator.dataset.state=state==='Đã kết nối thời gian thực'?'connected':'syncing';}};
 const registerButton=view.querySelector('#register');
 if(registerButton)registerButton.onclick=()=>send(`/auctions/${id}/register`,'POST');
 const refreshButton=view.querySelector('#refresh');
 if(refreshButton)refreshButton.onclick=()=>auctionDetail(id);
 const viewAllBids=view.querySelector('#view-all-bids');
 if(viewAllBids){
   const loadNextBidPage=async()=>{
     const nextPage=Number(viewAllBids.dataset.page||1);
     viewAllBids.disabled=true;
     const next=await request(`/auctions/${id}/bids?page=${nextPage}&size=100`,{auth:false}).catch(()=>null);
     const list=view.querySelector('.hb-bid-history');
     if(Array.isArray(next)&&list){
       list.insertAdjacentHTML('beforeend',renderBidRows(next,nextPage*100));
       if(next.length<100)viewAllBids.remove();
       else{viewAllBids.dataset.page=String(nextPage+1);viewAllBids.disabled=false;viewAllBids.textContent='Tải thêm lượt giá';}
     }else{
       viewAllBids.disabled=false;
       notice('Không tải được lịch sử lượt giá.',true);
     }
   };
   viewAllBids.onclick=async()=>{
     viewAllBids.disabled=true;
     const all=await request(`/auctions/${id}/bids?page=0&size=100`,{auth:false}).catch(()=>null);
     const list=view.querySelector('.hb-bid-history');
     if(Array.isArray(all)&&list){
       list.innerHTML=renderBidRows(all);
       if(all.length<100)viewAllBids.remove();
       else{viewAllBids.dataset.page='1';viewAllBids.textContent='Tải thêm lượt giá';viewAllBids.disabled=false;viewAllBids.onclick=loadNextBidPage;}
     }else{
       viewAllBids.disabled=false;
       notice('Không tải được lịch sử lượt giá.',true);
     }
   };
 }
 const stepCount=view.querySelector('#step-count');
 const suggested=view.querySelector('#suggested-price');
 const placeBid=view.querySelector('#place-bid');
 const refreshSuggested=()=>{
   const proposed=currentPrice+Number(a.BuocGia)*stepMultiplier;
   if(stepCount)stepCount.textContent=String(stepMultiplier);
   if(suggested)suggested.textContent=money(proposed);
   if(placeBid)placeBid.textContent=`⚒ Trả giá ${money(proposed)}`;
   return proposed;
 };
 view.querySelector('#step-minus')?.addEventListener('click',()=>{stepMultiplier=Math.max(1,stepMultiplier-1);refreshSuggested();});
 view.querySelector('#step-plus')?.addEventListener('click',()=>{stepMultiplier=Math.min(100000,stepMultiplier+1);refreshSuggested();});
 if(placeBid)placeBid.onclick=async()=>{
   placeBid.disabled=true;
   try{
     // Preflight against SQL Server immediately before submitting. This avoids
     // sending a bid calculated from an older price when the last poll is in flight.
     const latest=await request(`/auctions/${id}`,{auth:false});
     const latestPrice=Number(latest.GiaHienTai||0);
     if(latestPrice!==currentPrice||String(latest.TrangThai||'').toUpperCase()!=='ONGOING'){
       await auctionDetail(id);
       notice('Có người vừa trả giá trước bạn. Giá mới đã được cập nhật; vui lòng kiểm tra và xác nhận lại.',true);
       return;
     }
     const proposed=refreshSuggested();
     await request(`/auctions/${id}/bids`,{method:'POST',body:{giaDat:proposed},key:uuid()});
     // Re-read the committed server state after our own accepted bid.
     await auctionDetail(id);
     notice('Đặt giá thành công');
   }catch(error){
     // A competing bidder can still commit between preflight and POST. Refresh
     // before showing the server conflict so the next legal price is visible.
     try{await auctionDetail(id);}catch{}
     notice(error.message||'Không thể đặt giá. Dữ liệu phiên đã được đồng bộ lại.',true);
   }finally{
     if(placeBid.isConnected)placeBid.disabled=false;
   }
 };
 view.querySelector('#auto-form')?.addEventListener('submit',async ev=>{
   ev.preventDefault();
   const data=formdata(ev.target),cap=Number(data.giaToiDa);
   if(!Number.isSafeInteger(cap)||cap<=0){notice('Vui lòng nhập mức giá tối đa hợp lệ.',true);return;}
   await send(`/auctions/${id}/auto-bid`,'PUT',{giaToiDa:cap});
 });
 view.querySelector('#cancel-auto')?.addEventListener('click',()=>send(`/auctions/${id}/auto-bid`,'DELETE'));

 if(images.length>1){
   const showImage=index=>{
     galleryIndex=(index+images.length)%images.length;
     const image=view.querySelector('#auction-gallery-image');
     if(image)image.src=imageUrl(images[galleryIndex]);
     view.querySelectorAll('[data-gallery-index]').forEach(dot=>dot.classList.toggle('active',Number(dot.dataset.galleryIndex)===galleryIndex));
   };
   view.querySelector('#gallery-prev')?.addEventListener('click',()=>showImage(galleryIndex-1));
   view.querySelector('#gallery-next')?.addEventListener('click',()=>showImage(galleryIndex+1));
   view.querySelectorAll('[data-gallery-index]').forEach(dot=>dot.addEventListener('click',()=>showImage(Number(dot.dataset.galleryIndex))));
 }

 const clock=view.querySelector('#auction-countdown');
 if(clock&&['UPCOMING','ONGOING','PAUSED'].includes(status)){
   const label=view.querySelector('#clock-label');
   const hh=view.querySelector('#clock-hours');
   const mm=view.querySelector('#clock-minutes');
   const ss=view.querySelector('#clock-seconds');
   const clockState={status,startMs,endMs,serverOffsetMs,pausedRemainingMs:Number(a.ThoiGianConLaiMs??(a.TamDungLuc?(endMs-parseAuctionTime(a.TamDungLuc)):0))};

   const refreshServerState=()=>{
     if(auctionClockRefreshTimer||disposed)return;
     auctionClockRefreshTimer=setTimeout(()=>{
       auctionClockRefreshTimer=null;
       if(!disposed&&clock.isConnected)scheduleLiveRefresh(false);
     },1000);
   };

   const tick=()=>{
     if(disposed||!clock.isConnected)return;
     const now=Date.now()+clockState.serverOffsetMs;
     let target=NaN;
     let clockText='TRẠNG THÁI PHIÊN';
     let clockClass='upcoming';
     let waitingForServer=false;

     if(clockState.status==='UPCOMING'){
       if(Number.isFinite(clockState.startMs)&&now<clockState.startMs){
         target=clockState.startMs;
         clockText='BẮT ĐẦU SAU';
         clockClass='upcoming';
       }else if(Number.isFinite(clockState.startMs)){
         // The countdown has reached zero. Keep checking the server until its
         // lifecycle worker changes UPCOMING to ONGOING.
         clockText='ĐANG MỞ PHIÊN';
         clockClass='upcoming';
         waitingForServer=true;
       }else{
         clockText='CHƯA CÓ THỜI GIAN BẮT ĐẦU HỢP LỆ';
         clockClass='upcoming';
       }
     }else if(clockState.status==='PAUSED'){
       clockText='TẠM DỪNG · THỜI GIAN ĐƯỢC GIỮ NGUYÊN';
       clockClass='paused';
     }else if(clockState.status==='ONGOING'){
       if(Number.isFinite(clockState.startMs)&&now<clockState.startMs){
         target=clockState.startMs;
         clockText='BẮT ĐẦU SAU';
         clockClass='upcoming';
         waitingForServer=true;
       }else if(Number.isFinite(clockState.endMs)&&now<clockState.endMs){
         target=clockState.endMs;
         clockText='THỜI GIAN CÒN LẠI';
         clockClass='live';
       }else if(Number.isFinite(clockState.endMs)){
         clockText='ĐANG CHỜ HỆ THỐNG CHỐT PHIÊN';
         clockClass='ended';
         waitingForServer=true;
       }else{
         clockText='CHƯA CÓ THỜI GIAN KẾT THÚC HỢP LỆ';
         clockClass='live';
       }
     }

     const remaining=clockState.status==='PAUSED'
       ?Math.max(0,Math.ceil(clockState.pausedRemainingMs/1000))
       :Number.isFinite(target)?Math.max(0,Math.ceil((target-now)/1000)):0;
     const h=Math.floor(remaining/3600);
     const m=Math.floor((remaining%3600)/60);
     const sec=remaining%60;

     if(hh)hh.textContent=String(h).padStart(2,'0');
     if(mm)mm.textContent=String(m).padStart(2,'0');
     if(ss)ss.textContent=String(sec).padStart(2,'0');
     if(label)label.textContent=clockText;

     clock.classList.remove('upcoming','live','ended','expired');
     clock.classList.add(clockClass);
     if(waitingForServer)refreshServerState();
     else if(auctionClockRefreshTimer){
       clearTimeout(auctionClockRefreshTimer);
       auctionClockRefreshTimer=null;
     }
     if(clockState.status==='ONGOING'&&remaining===0)clock.classList.add('expired');
   };

   tick();
   auctionClockTimer=setInterval(tick,1000);

   let liveRefreshBusy=false;
   let liveRefreshAgain=false;
   let liveRefreshNeedsFull=false;
   let lastKnownBidCount=Number(a.SoLuotGia??history.length);
   let lastKnownStartTime=String(startTime||'');
   let lastKnownEndTime=String(endTime||'');
   const refreshLiveSnapshot=async()=>{
     if(disposed||!clock.isConnected)return;

     // Poll the small auction snapshot every second. Only fetch the bid history
     // when the price/count changes, keeping the demo responsive without
     // querying the full history on every heartbeat.
     const latest=await request(`/auctions/${id}`,{auth:false});
     if(disposed||!clock.isConnected)return;

     const latestStatus=String(latest.TrangThai||'UPCOMING').toUpperCase();
     if(latestStatus!==clockState.status){
       await auctionDetail(id);
       return;
     }

     const nextPrice=Number(latest.GiaHienTai||0);
     const total=Number(latest.SoLuotGia??lastKnownBidCount);
     const nextStart=String(latest.ThoiGianBatDau||'');
     const nextEnd=String(latest.ThoiGianKetThucHienTai||'');
     const priceChanged=nextPrice!==currentPrice;
     const historyChanged=total!==lastKnownBidCount||priceChanged;
     const timeChanged=nextStart!==lastKnownStartTime||nextEnd!==lastKnownEndTime;
     const freshBids=historyChanged
       ?await request(`/auctions/${id}/bids?size=20`,{auth:false})
       :null;
     if(disposed||!clock.isConnected)return;

     currentPrice=nextPrice;
     lastKnownBidCount=total;
     lastKnownStartTime=nextStart;
     lastKnownEndTime=nextEnd;

     const countNode=view.querySelector('#auction-bid-count');
     const historyTotal=view.querySelector('#auction-history-total');
     const priceNode=view.querySelector('#auction-current-price');
     const historyNode=view.querySelector('#auction-history-list');
     const timeStartNode=view.querySelector('#auction-start-stamp');
     const timeEndNode=view.querySelector('#auction-end-stamp');
     const viewAllNode=view.querySelector('#view-all-bids');
     const cancelAutoNode=view.querySelector('#cancel-auto');

     if(countNode)countNode.textContent=String(total);
     if(historyTotal)historyTotal.textContent=`${total} lượt giá`;
     if(viewAllNode)viewAllNode.hidden=total<=20;
     if(priceNode)priceNode.textContent=money(currentPrice);
     if(historyChanged&&historyNode){
       const rows=Array.isArray(freshBids)?freshBids:[];
       historyNode.className=rows.length?'hb-bid-history':'empty';
       historyNode.innerHTML=rows.length
         ?renderBidRows(rows)
         :'Chưa có lượt trả giá hợp lệ. Hãy là người đầu tiên khi phiên bắt đầu.';
     }
     if(timeStartNode&&timeChanged)timeStartNode.textContent=stamp(latest.ThoiGianBatDau);
     if(timeEndNode&&timeChanged)timeEndNode.textContent=stamp(latest.ThoiGianKetThucHienTai);

     clockState.startMs=parseAuctionTime(latest.ThoiGianBatDau);
     clockState.endMs=parseAuctionTime(latest.ThoiGianKetThucHienTai);
     clockState.pausedRemainingMs=Number(latest.ThoiGianConLaiMs??(latest.TamDungLuc?(clockState.endMs-parseAuctionTime(latest.TamDungLuc)):0));
     const latestServerNow=parseAuctionTime(latest.ServerNow);
     clockState.serverOffsetMs=Number.isFinite(latestServerNow)?latestServerNow-Date.now():clockState.serverOffsetMs;
     clock.dataset.start=latest.ThoiGianBatDau||'';
     clock.dataset.end=latest.ThoiGianKetThucHienTai||'';
     if(auctionClockRefreshTimer){
       clearTimeout(auctionClockRefreshTimer);
       auctionClockRefreshTimer=null;
     }
     tick();

     if(historyChanged)updatePersonalBidStatus();
     if(priceChanged){
       const autoInput=view.querySelector('#auto-form input[name="giaToiDa"]');
       if(autoInput)autoInput.min=String(currentPrice+Number(latest.BuocGia||0));
       refreshSuggested();
     }
     if(cancelAutoNode)cancelAutoNode.disabled=clockState.endMs-(Date.now()+clockState.serverOffsetMs)<=30000;
   };

   const scheduleLiveRefresh=(full=false)=>{
     if(full)liveRefreshNeedsFull=true;
     if(auctionLiveRefreshTimer)return;
     auctionLiveRefreshTimer=setTimeout(async()=>{
       auctionLiveRefreshTimer=null;
       if(disposed||!clock.isConnected)return;
       if(liveRefreshBusy){
         liveRefreshAgain=true;
         return;
       }
       liveRefreshBusy=true;
       try{
         if(liveRefreshNeedsFull){
           liveRefreshNeedsFull=false;
           await auctionDetail(id);
           return;
         }
         await refreshLiveSnapshot();
       }catch(error){
         // The next SSE event/heartbeat or fallback poll will retry.
       }finally{
         liveRefreshBusy=false;
         if(liveRefreshAgain||liveRefreshNeedsFull){
           liveRefreshAgain=false;
           scheduleLiveRefresh(false);
         }
       }
     },100);
   };

   // The event stream is public because the auction price/history are public.
   // It reconnects automatically if the browser, network or Cloudflare closes it.
   const controller=new AbortController();
   streamAbort=controller;
   let streamConnected=false;
   let lastStreamActivity=Date.now();
   const connectAuctionStream=async()=>{
     let retryDelay=1000;
     while(!disposed&&!controller.signal.aborted){
       try{
         const response=await fetch(API+`/auctions/${id}/stream`,{
           headers:{Accept:'text/event-stream'},
           cache:'no-store',
           signal:controller.signal
         });
         if(!response.ok||!response.body)throw new Error(`Auction stream HTTP ${response.status}`);
         streamConnected=true;
         updateLiveIndicator('Đã kết nối thời gian thực');
         lastStreamActivity=Date.now();
         retryDelay=1000;
         const reader=response.body.getReader();
         const decoder=new TextDecoder();
         let buffer='';
         while(!controller.signal.aborted){
           const {value,done}=await reader.read();
           if(done)break;
           buffer+=decoder.decode(value,{stream:true}).replace(/\r\n/g,'\n');
           let boundary;
           while((boundary=buffer.indexOf('\n\n'))>=0){
             const block=buffer.slice(0,boundary);
             buffer=buffer.slice(boundary+2);
             lastStreamActivity=Date.now();
             const eventName=(block.match(/^event:\s*([^\n]+)/m)||[])[1]?.trim()||'message';
             if(eventName==='STATE')scheduleLiveRefresh(true);
             else if(['BID','EXTENSION','AUTO_BID_CONFIGURED','AUTO_BID_CANCELED'].includes(eventName)){
               if(eventName==='EXTENSION')notice('Phiên được gia hạn 30 giây vì có lượt đặt giá hợp lệ.');
               scheduleLiveRefresh(false);
             }
           }
         }
       }catch(error){
         if(controller.signal.aborted)break;
       }
       streamConnected=false;
       updateLiveIndicator('Đang đồng bộ lại qua máy chủ');
       if(controller.signal.aborted||disposed)break;
       await new Promise(resolve=>{
         const timer=setTimeout(resolve,retryDelay);
         controller.signal.addEventListener('abort',()=>{
           clearTimeout(timer);
           resolve();
         },{once:true});
       });
       retryDelay=Math.min(retryDelay*2,10000);
     }
   };
   connectAuctionStream();

   // SSE gives near-instant updates. A one-second snapshot poll is retained
   // even while SSE is connected: some reverse proxies/tunnels keep the stream
   // open but delay/drop business events. This guarantees every viewer catches
   // up promptly and prevents bids being submitted against a stale price.
   auctionLivePollTimer=setInterval(()=>scheduleLiveRefresh(false),1000);
 }

}
/** PAY-UC01 / PAY-UC05: screenshot-only walkthrough; deliberately has no fetch, API or wallet mutation. */
function paymentDemo(){
  const choices={
    VNPAY:{name:'VNPay',short:'VNPAY',hint:'Mô phỏng bước xác nhận tại cổng thanh toán VNPay.'},
    MOMO:{name:'MoMo',short:'MOMO',hint:'Mô phỏng bước xác nhận bằng ví điện tử MoMo.'},
    BANK:{name:'Chuyển khoản / QR',short:'CK / QR',hint:'Mô phỏng hướng dẫn quét QR hoặc chuyển khoản ngân hàng.'}
  };
  const demoLabels=[['VNPAY','VNPay','Cổng thanh toán điện tử'],['MOMO','MoMo','Ví điện tử'],['BANK','Chuyển khoản / QR','Chuyển khoản ngân hàng']];
  view.innerHTML=header('Thanh toán mẫu · SRS V2.0',
    'Minh họa quy trình PAY-UC01 và phương thức thanh toán; dùng để chụp màn hình testcase, không giao dịch thật.')+
    `<div class="hb-pay-demo-banner" role="note"><strong>CHẾ ĐỘ DEMO — KHÔNG CHUYỂN TIỀN</strong><span>Không dùng tài khoản merchant, không phát sinh giao dịch và không thay đổi số dư ví hoặc dữ liệu SQL Server.</span></div>
    <div class="hb-pay-demo-progress" aria-label="Các bước mô phỏng"><div class="active" data-demo-step="1"><span>1</span> Chọn phương thức</div><div data-demo-step="2"><span>2</span> Xác nhận</div><div data-demo-step="3"><span>3</span> Kết quả</div></div>
    <div class="hb-pay-demo-grid"><section class="panel hb-pay-demo-input"><h3>Thông tin thanh toán mẫu</h3><form id="hb-pay-demo-form" class="stack">
      <div><p class="hb-pay-demo-caption">Chọn phương thức</p><div class="hb-pay-demo-methods">
        ${demoLabels.map(([code,title,description])=>`<label class="hb-pay-demo-method"><input type="radio" name="method" value="${code}" ${code==='VNPAY'?'checked':''}><span class="hb-pay-demo-method-icon ${code.toLowerCase()}">${code==='BANK'?'QR':code==='MOMO'?'M':'V'}</span><span><strong>${esc(title)}</strong><small>${esc(description)}</small></span></label>`).join('')}
      </div></div>
      <div class="field"><label for="hb-pay-demo-amount">Số tiền mô phỏng (VND)</label><input id="hb-pay-demo-amount" name="amount" type="number" min="1000" max="100000000" step="1000" value="100000" required inputmode="numeric"></div>
      <div class="field"><label for="hb-pay-demo-purpose">Mục đích thanh toán</label><select id="hb-pay-demo-purpose" name="purpose"><option value="TOPUP">Nạp tiền vào ví HueBid</option><option value="ORDER">Thanh toán đơn hàng trúng đấu giá (minh họa)</option></select></div>
      <button type="submit" class="action">Xem quy trình thanh toán mẫu</button>
      <small class="muted">Các nút trong trang này chỉ thay đổi giao diện trên trình duyệt. Không tạo mã giao dịch thực.</small>
    </form></section><section class="panel hb-pay-demo-preview" aria-live="polite"><h3>Giao diện giao dịch mẫu</h3><div id="hb-pay-demo-output" class="hb-pay-demo-placeholder"><span class="hb-pay-demo-placeholder-mark">◇</span><strong>Chưa tạo bản mô phỏng</strong><p>Chọn phương thức và số tiền bên trái để xem các màn hình xác nhận, thành công hoặc thất bại.</p></div></section></div>
    <div class="hb-pay-demo-footer"><a href="#/wallet" class="minor">Về ví HueBid</a><span>TEST DATA · Minh chứng giao diện, không phải giao dịch ngân hàng</span></div>`;
  const form=view.querySelector('#hb-pay-demo-form');
  const output=view.querySelector('#hb-pay-demo-output');
  const steps=view.querySelectorAll('[data-demo-step]');
  let sequence=0,last=null;
  const markStep=step=>steps.forEach(item=>item.classList.toggle('active',Number(item.dataset.demoStep)===step));
  const fakeCode=()=>`DEMO-${String(++sequence).padStart(4,'0')}`;
  const genericDetails=payment=>`
    <div class="hb-pay-demo-receipt"><div><span>Phương thức</span><strong>${esc(choices[payment.method].name)}</strong></div>
    <div><span>Mục đích</span><strong>${payment.purpose==='ORDER'?'Thanh toán đơn hàng (mẫu)':'Nạp tiền ví (mẫu)'}</strong></div>
    <div><span>Mã mô phỏng</span><strong>${esc(payment.code)}</strong></div>
    <div><span>Số tiền</span><strong class="hb-pay-demo-amount">${money(payment.amount)}</strong></div></div>`;
  const providerPane=payment=>payment.method==='BANK'
    ? `<div class="hb-pay-demo-bank"><div class="hb-pay-demo-qrbox" role="img" aria-label="Vị trí QR mô phỏng, không thể quét thanh toán"><span>QR DEMO</span><small>KHÔNG QUÉT ĐƯỢC</small></div><div><strong>Thông tin chuyển khoản minh họa</strong><p>Người nhận: HueBid — Bản trình diễn</p><p>Ngân hàng: Không áp dụng</p><p>Số tài khoản: Không có</p><p>Nội dung mẫu: ${esc(payment.code)}</p><small>Không có mã QR hay số tài khoản thực; tuyệt đối không chuyển tiền.</small></div></div>`
    : `<div class="hb-pay-demo-gateway"><span class="hb-pay-demo-brand ${payment.method.toLowerCase()}">${esc(choices[payment.method].short)}</span><div><strong>Cổng thanh toán ${esc(choices[payment.method].name)} (mô phỏng)</strong><p>${esc(choices[payment.method].hint)}</p><small>Không chuyển hướng tới VNPay/MoMo; không thu tiền hoặc kiểm tra tài khoản bên ngoài.</small></div></div>`;
  const paintReview=payment=>{
    markStep(2);
    output.innerHTML=`<div class="hb-pay-demo-watermark">DEMO · KHÔNG CÓ HIỆU LỰC</div>
      <span class="hb-pay-demo-state pending">Chờ xác nhận (mô phỏng)</span>
      <h4>Xác nhận giao dịch</h4>${providerPane(payment)}${genericDetails(payment)}
      <div class="hb-pay-demo-controls"><button type="button" class="action" data-demo-finish="success">Giả lập thành công</button><button type="button" class="minor" data-demo-finish="failure">Giả lập thất bại</button></div>
      <p class="muted hb-pay-demo-disclaimer">Hai nút trên chỉ tạo ảnh trạng thái để kiểm thử giao diện. Không có callback/IPN hay cập nhật số dư.</p>`;
  };
  const paintResult=(payment,success)=>{
    markStep(3);
    output.innerHTML=`<div class="hb-pay-demo-watermark">DEMO · KHÔNG CÓ HIỆU LỰC</div><span class="hb-pay-demo-state ${success?'done':'failed'}">${success?'Thành công (mô phỏng)':'Thất bại (mô phỏng)'}</span>
      <div class="hb-pay-demo-result-icon ${success?'done':'failed'}" aria-hidden="true">${success?'✓':'×'}</div>
      <h4>${success?'Đã giả lập thanh toán thành công':'Giao dịch mô phỏng không thành công'}</h4>
      <p>${success?'Đây là ảnh minh họa kết quả theo quy trình, không phải bằng chứng đã thanh toán.':'Bạn có thể quay lại màn hình xác nhận để thử lại tình huống giả lập.'}</p>
      ${genericDetails(payment)}<div class="hb-pay-demo-alert">Số dư ví HueBid <b>không thay đổi</b>. Không phát sinh giao dịch, email hoặc tin nhắn xác nhận thực tế.</div>
      <div class="hb-pay-demo-controls"><button type="button" class="minor" data-demo-back="true">Quay lại xác nhận</button><button type="button" class="action" data-demo-reset="true">Tạo mô phỏng khác</button></div>`;
  };
  form.onsubmit=event=>{
    event.preventDefault();
    const d=formdata(form),amount=Number(d.amount);
    if(!choices[d.method]||!Number.isSafeInteger(amount)||amount<1000||amount>100000000){notice('Chọn phương thức và số tiền từ 1.000 đến 100.000.000 VND.',true);return;}
    last={method:d.method,amount,purpose:d.purpose,code:fakeCode()};
    paintReview(last);
  };
  output.addEventListener('click',event=>{
    const b=event.target.closest('button');if(!b||!last)return;
    if(b.dataset.demoFinish==='success')paintResult(last,true);
    else if(b.dataset.demoFinish==='failure')paintResult(last,false);
    else if(b.dataset.demoBack==='true')paintReview(last);
    else if(b.dataset.demoReset==='true'){
      markStep(1);last=null;
      output.innerHTML='<div class="hb-pay-demo-placeholder"><strong>Sẵn sàng tạo bản mô phỏng mới</strong><p>Chọn số tiền hoặc phương thức rồi nhấn Xem quy trình thanh toán mẫu.</p></div>';
    }
  });
}

async function wallet(){
  clearTimeout(walletPollTimer);walletPollTimer=null;
  // PAY-UC01..05: only the verified API changes balances. The inline sample never calls an API.
  const [w,entries,capabilities,extraGateways,latestGateway,profile]=await Promise.all([
    request('/wallet'),request('/wallet/history?size=100'),request('/wallet/capabilities'),
    request('/wallet/gateway-capabilities').catch(()=>({vnpayEnabled:false,momoEnabled:false})),
    request('/wallet/gateway-topups/current').catch(()=>null),
    request('/account/me').catch(()=>null)
  ]);
  if(disposed)return;
  const qrReady=capabilities.qrTransferEnabled===true;
  const adminTestCreditReady=capabilities.adminTestCreditEnabled===true;
  const isAdminRole=host.getRoles().some(role=>String(role).toUpperCase()==='ADMIN');
  const vnpReady=extraGateways?.vnpayEnabled===true;
  const momoReady=extraGateways?.momoEnabled===true;
  const methods={VNPAY:{name:'VNPay',enabled:vnpReady},MOMO:{name:'MoMo',enabled:momoReady},BANK:{name:'Chuyển khoản ngân hàng / QR',enabled:qrReady}};
  const transactions=Array.isArray(entries)?entries:[];
  const recentTopupTotal=transactions.filter(r=>String(r.LoaiGiaoDich)==='TOPUP')
    .reduce((sum,r)=>sum+Number(r.SoTien||0),0);
  let creditTargets=[],creditTargetsError=null;
  if(adminTestCreditReady){
    try{creditTargets=await request('/wallet/admin/credit-targets');}
    catch(err){creditTargetsError=err.message;}
  }
  const creditTargetOptions=items=>items.map(u=>{
    const id=Number(u.MaNguoiDung);
    const account=String(u.TenDangNhap||u.Email||`Tài khoản #${id}`);
    const contact=u.TenDangNhap&&u.Email?` · ${u.Email}`:'';
    return `<option value="${esc(id)}">#${esc(id)} · ${esc(account)}${esc(contact)}</option>`;
  }).join('');
  if(qrReady){
    const current=await request('/wallet/topups/current').catch(()=>null);
    if(current)activeTopup=current;
    else if(activeTopup?.maGiaoDichThanhToan){
      activeTopup=await request(`/wallet/topups/${Number(activeTopup.maGiaoDichThanhToan)}`).catch(()=>activeTopup);
    }
  }else activeTopup=null;
  const activeTopupExists=activeTopup&&['PENDING','REVIEW'].includes(activeTopup.trangThai);
  // Keep existing ADMIN top-up form and callbacks unchanged (same API and idempotency key).
  const adminCreditPanel=adminTestCreditReady?`
    <section class="admin-test-credit">
      <h3>Cấp tiền thử nghiệm cho tài khoản</h3>
      <div class="note">Chỉ ADMIN ACTIVE được sử dụng trên database HueBidDemo. Tiền được cộng vào ví người nhận, không trừ ví ADMIN; mọi thao tác đều ghi giao dịch, sổ cái và mã người cấp.</div>
      ${creditTargetsError?`<div class="note error">${esc(creditTargetsError)}</div>`:''}
      <form id="admin-credit" class="stack">
        <div class="field">
          <label for="credit-target-search">Tìm tài khoản nhận tiền</label>
          <input id="credit-target-search" type="search" autocomplete="off" placeholder="Nhập mã tài khoản, tên đăng nhập hoặc email">
        </div>
        <div class="field">
          <label for="credit-user-id">Chọn người nhận (chỉ tài khoản đang hoạt động)</label>
          <select id="credit-user-id" name="targetUserId" required ${creditTargets.length?'':'disabled'}>
            ${creditTargets.length?creditTargetOptions(creditTargets):'<option value="">Không có tài khoản đang hoạt động</option>'}
          </select>
        </div>
        <div class="field"><label for="credit-amount">Số tiền cấp (VND)</label><input id="credit-amount" name="amount" type="number" min="1" step="1" required inputmode="numeric" placeholder="Nhập số tiền"></div>
        <div class="field"><label for="credit-note">Nội dung ghi nhận</label><input id="credit-note" name="note" type="text" maxlength="300" value="Cấp số dư thử nghiệm bởi ADMIN"></div>
        <button class="action" type="submit" ${creditTargets.length?'':'disabled'}>Xác nhận cấp tiền</button>
      </form>
      <small class="muted">Có thể chọn chính tài khoản ADMIN hoặc bất kỳ tài khoản ACTIVE nào trong danh sách.</small>
    </section>`:
    isAdminRole?`<div class="note">Chức năng cấp tiền thử nghiệm hiện đang tắt. Chỉ mở trên profile <b>dev</b> và database <b>HueBidDemo</b> khi bật cấu hình HUEBID_ADMIN_TEST_CREDIT_ENABLED=true. Không bật trên database HueBid đang sử dụng thật.</div>`:'';

  const statusText={
    PENDING:'Đang chờ ngân hàng xác nhận',
    SUCCESS:'Thanh toán thành công',
    EXPIRED:'Mã QR đã hết hạn',
    REVIEW:'Cần đối soát thủ công'
  };
  const topupCard=activeTopup?(()=>{
    const t=activeTopup, pending=t.trangThai==='PENDING', paid=t.trangThai==='SUCCESS';
    const qr=pending&&t.qrImageUrl?`<img class="hb-payment-qr" src="${esc(t.qrImageUrl)}" alt="Mã QR chuyển khoản HueBid" loading="eager">`:'';
    return `<section class="panel hb-topup-card">
      <div class="hb-topup-head"><div><h3>Yêu cầu nạp tiền #${esc(t.maGiaoDichThanhToan)}</h3><span class="pill" data-topup-status>${esc(statusText[t.trangThai]||displayValue(t.trangThai))}</span></div>
        <strong>${money(t.soTien)}</strong>
      </div>
      ${qr}
      <div class="hb-payment-details">
        ${pair('Ngân hàng',t.nganHang||'—')}
        ${pair('Số tài khoản',t.soTaiKhoan||'—')}
        ${pair('Chủ tài khoản',t.chuTaiKhoan||'—')}
        ${pair('Số tiền',money(t.soTien))}
        ${pair('Nội dung chuyển khoản',t.maNoiDungChuyenKhoan||'—')}
        ${pair('Hạn thanh toán',t.ngayHetHan?stamp(t.ngayHetHan):'—')}
      </div>
      ${pending?`<div class="note">Mở ứng dụng ngân hàng, quét QR và giữ nguyên số tiền cùng nội dung chuyển khoản. Không tự sửa mã giao dịch. HueBid sẽ tự cập nhật khi nhận IPN hợp lệ.</div>
        <div class="actionbar"><button type="button" class="minor" id="copy-payment-code">Sao chép nội dung chuyển khoản</button><button type="button" class="minor" id="refresh-payment">Kiểm tra trạng thái</button></div>
        <p class="muted">Trang tự kiểm tra trạng thái mỗi 3 giây. Không đóng trang nếu muốn theo dõi trực tiếp.</p>`
        : paid?`<div class="note">SePay đã xác minh giao dịch. Số dư ví và sổ giao dịch đã được cập nhật.</div>`
        : `<div class="note error">Giao dịch chưa được tự động cộng tiền. HueBid yêu cầu đối soát thủ công để tránh ghi nhận sai số tiền.</div>`}
    </section>`;
  })():'';


  const gatewayStatus=latestGateway?`<section class="panel hb-gateway-status">
    <h3>Giao dịch ${esc(latestGateway.phuongThucTT)} gần nhất #${esc(latestGateway.maGiaoDichThanhToan)}</h3>
    ${pair('Số tiền',money(latestGateway.soTien))}
    ${pair('Trạng thái',latestGateway.trangThai)}
    ${pair('Mã tham chiếu',latestGateway.maThamChieu)}
    <small class="muted">Chỉ thông báo thanh toán hợp lệ do máy chủ xác minh mới được ghi vào số dư ví.</small>
    <div class="actionbar"><button type="button" class="minor" id="refresh-gateway">Kiểm tra trạng thái</button></div>
  </section>`:'';
  const bankName=profile?.tenNganHang||'Chưa liên kết';
  const bankNumber=String(profile?.soTaiKhoanNganHang||'');
  const hiddenBankNumber=bankNumber?`•••• ${esc(bankNumber.slice(-4))}`:'Chưa cập nhật';
  const bankOwner=profile?.tenChuTaiKhoan||'Chưa cập nhật';
  const recentTopupsLabel='Tổng nạp trong lịch sử gần đây';
  const summary=`<div class="hb-wallet-summary" aria-label="Tổng quan ví">
    <section class="hb-wallet-total"><span>Tổng số dư ví</span><strong>${money(Number(w.SoDuKhaDung||0)+Number(w.SoDuBiKhoa||0))}</strong></section>
    <section class="hb-wallet-stat"><span>Số dư có thể sử dụng</span><strong>${money(w.SoDuKhaDung)}</strong><small>Sẵn sàng để đặt cọc & thanh toán</small></section>
    <section class="hb-wallet-stat"><span>Tiền cọc đang giữ</span><strong>${money(w.SoDuBiKhoa)}</strong><small>Đang tạm khóa cho các phiên đấu giá</small></section>
    <section class="hb-wallet-stat"><span>${recentTopupsLabel}</span><strong>${money(recentTopupTotal)}</strong><small>Tính trên các giao dịch nạp tiền gần nhất</small></section>
    <section class="hb-wallet-stat"><span>Giao dịch gần đây</span><strong>${transactions.length}</strong><small>Giao dịch đã hoàn tất</small></section>
  </div>`;
  const depositEntries=transactions.filter(t=>['DEPOSIT_HOLD','DEPOSIT_RELEASE','FORFEIT_DEPOSIT'].includes(String(t.LoaiGiaoDich)));
  const refundEntries=transactions.filter(t=>['DEPOSIT_RELEASE','REFUND'].includes(String(t.LoaiGiaoDich)));
  const reviewEvents=(rows)=>rows.length?`<ul class="hb-wallet-event-list">${rows.slice(0,8).map(t=>`<li><span>${esc(displayValue(t.LoaiGiaoDich))} · #${esc(t.MaSoGiaoDich)}</span><strong>${money(t.SoTien)}</strong><small>${esc(stamp(t.NgayTao))}</small></li>`).join('')}</ul>`
    :'<p class="muted">Chưa có phát sinh nào được ghi trong lịch sử giao dịch đã tải.</p>';
  const tabs=`<div class="hb-wallet-tabs" role="tablist" aria-label="Chọn chức năng ví">
      <button type="button" role="tab" data-wallet-tab="topup" aria-selected="true">Nạp tiền</button>
      <button type="button" role="tab" data-wallet-tab="deposit" aria-selected="false">Tiền cọc</button>
      <button type="button" role="tab" data-wallet-tab="refund" aria-selected="false">Hoàn tiền cọc</button>
      <button type="button" role="tab" data-wallet-tab="order" aria-selected="false">Thanh toán đơn hàng</button>
      <button type="button" role="tab" data-wallet-tab="bank" aria-selected="false">Tài khoản ngân hàng</button>
    </div>`;
  const topupTab=`<section id="hb-wallet-tab-topup" class="hb-wallet-tab-content" role="tabpanel" data-wallet-content="topup">
    <div class="hb-wallet-topup-grid"><div>
      <h3>Nạp tiền vào ví HueBid</h3>
      <p class="muted">Chọn phương thức và số tiền cần nạp.</p>
      <form id="hb-wallet-topup-form" class="stack" novalidate>
        <select name="method" id="hb-wallet-method" required hidden aria-label="Phương thức thanh toán">
          <option value="">Chọn phương thức</option><option value="BANK">Chuyển khoản ngân hàng / QR</option><option value="VNPAY">VNPay</option><option value="MOMO">MoMo</option>
        </select>
        <div class="field"><label for="hb-wallet-amount">Số tiền nạp (đồng)</label>
          <input id="hb-wallet-amount" name="amount" type="number" min="1" step="1" inputmode="numeric" placeholder="Nhập số tiền muốn nạp" required></div>
        <div class="hb-wallet-presets" aria-label="Số tiền gợi ý">
          ${[100000,500000,1000000,5000000].map(n=>`<button type="button" data-wallet-preset="${n}">${money(n)}</button>`).join('')}
        </div>
        <fieldset class="hb-methods"><legend>Phương thức thanh toán</legend>
          ${[['BANK','QR','Chuyển khoản ngân hàng','Thanh toán bằng mã QR'],['VNPAY','VNP','VNPay','Cổng thanh toán trực tuyến'],['MOMO','MoMo','MoMo','Ví điện tử']].map(([code,icon,label,desc])=>`<label class="hb-method-card"><input type="radio" name="method-choice" value="${code}"><span class="hb-method-icon ${code.toLowerCase()}">${icon}</span><span><strong>${label}</strong><small>${desc}</small></span><span class="hb-method-state">${methods[code]?.enabled?'Đã kết nối':'Xem mẫu'}</span></label>`).join('')}
        </fieldset>
        <p id="hb-wallet-provider-note" class="hb-wallet-info" role="status">Chọn phương thức để xem trạng thái hỗ trợ thanh toán.</p>
        <div class="hb-wallet-pay-actions">
          <button id="hb-wallet-demo-action" type="button" class="minor">Hướng dẫn nạp tiền</button>
          <button id="hb-wallet-real-action" type="submit" class="action" disabled>Tiếp tục nạp tiền</button>
        </div>
        <small class="muted">Thanh toán mẫu không dùng tiền thật, không ghi giao dịch và không thay đổi số dư. Thanh toán thật chỉ mở khi có kết nối cổng thanh toán hợp lệ.</small>
      </form>
    </div><aside class="hb-wallet-note"><h4>Lưu ý khi nạp tiền</h4>
      <p>Chỉ giao dịch được máy chủ xác minh thành công mới được cộng vào số dư khả dụng.</p>
    </aside></div>
    <section id="hb-wallet-demo-inline" class="hb-wallet-demo-inline" aria-live="polite" hidden></section>
  </section>`;
  const depositTab=`<section id="hb-wallet-tab-deposit" class="hb-wallet-tab-content" role="tabpanel" data-wallet-content="deposit" hidden>
    <h3>Tiền cọc tham gia đấu giá</h3><p>Khoản tiền cọc sẽ được tạm khóa trong ví ngay khi bạn đăng ký tham gia một phiên đấu giá.</p>
    <div class="hb-wallet-mini-balances"><div><span>Số dư khả dụng</span><b>${money(w.SoDuKhaDung)}</b></div><div><span>Đang tạm khóa (Tiền cọc)</span><b>${money(w.SoDuBiKhoa)}</b></div></div>
    <a class="minor" href="#/auctions">Xem phiên đấu giá để đặt cọc</a><h4>Lịch sử giữ và hoàn tiền cọc</h4>${reviewEvents(depositEntries)}
    <p class="muted">Việc đặt cọc phải thực hiện trong phiên đấu giá. Không thể tự nhập số tiền để khóa cọc ngoài phiên.</p>
  </section>`;
  const refundTab=`<section id="hb-wallet-tab-refund" class="hb-wallet-tab-content" role="tabpanel" data-wallet-content="refund" hidden>
    <h3>Hoàn tiền cọc</h3><p>Tiền cọc sẽ được tự động hoàn lại vào số dư khả dụng của bạn ngay sau khi phiên đấu giá kết thúc (đối với các trường hợp không trúng thầu hoặc đủ điều kiện hoàn cọc)</p>
    <p class="hb-wallet-info">Quá trình hoàn tiền diễn ra hoàn toàn tự động. Nếu có thắc mắc về khoản hoàn cọc, vui lòng kiểm tra chi tiết ở bảng Lịch sử giao dịch bên dưới hoặc liên hệ bộ phận hỗ trợ.</p>
    <h4>Các khoản hoàn được ghi nhận gần đây</h4>${reviewEvents(refundEntries)}
  </section>`;
  const orderTab=`<section id="hb-wallet-tab-order" class="hb-wallet-tab-content" role="tabpanel" data-wallet-content="order" hidden>
    <h3>Thanh toán đơn hàng trúng đấu giá</h3><p>Sau khi trúng đấu giá, bạn thanh toán số tiền còn lại trong mục Đơn hàng. Khoản tiền cọc hợp lệ được tính vào giá trị đơn.</p>
    <a class="action hb-wallet-link-button" href="#/orders">Xem đơn hàng cần thanh toán</a>
    <p class="muted">Hệ thống chỉ ghi nhận thanh toán khi ví đủ số dư và đơn hàng còn thời hạn thanh toán hợp lệ.</p>
  </section>`;
  const bankTab=`<section id="hb-wallet-tab-bank" class="hb-wallet-tab-content" role="tabpanel" data-wallet-content="bank" hidden>
    <h3>Tài khoản ngân hàng đã liên kết</h3>
    <p><span class="muted">Ngân hàng:</span> <b>${esc(bankName)}</b></p>
    <p><span class="muted">Số tài khoản:</span> <b>${hiddenBankNumber}</b></p>
    <p><span class="muted">Chủ tài khoản:</span> <b>${esc(bankOwner)}</b></p>
    <a class="minor" href="#/account">Cập nhật thông tin</a>
    <p class="hb-wallet-info">Tính năng rút tiền trực tiếp về tài khoản ngân hàng đang được hoàn thiện nhằm đảm bảo quy trình xác thực và bảo mật tối đa cho người dùng.</p>
  </section>`;
  const historyPanel=`<section id="hb-wallet-history" class="panel hb-wallet-history">
    <div class="hb-wallet-section-title"><div><h3>Lịch sử giao dịch</h3><p class="muted">Danh sách toàn bộ giao dịch nạp tiền, đặt cọc và thanh toán đã được ghi nhận trên hệ thống.</p></div><span class="pill">${transactions.length} giao dịch gần nhất</span></div>
    <div class="hb-wallet-filters"><div class="field"><label for="hb-wallet-filter-type">Loại giao dịch</label><select id="hb-wallet-filter-type"><option value="ALL">Tất cả</option>
      <option value="TOPUP">Nạp tiền</option><option value="DEPOSIT_HOLD">Khóa tiền cọc</option><option value="DEPOSIT_RELEASE">Hoàn tiền cọc</option>
      <option value="ORDER_PAYMENT">Thanh toán đơn hàng</option><option value="REFUND">Hoàn tiền</option></select></div>
      <div class="field"><label for="hb-wallet-filter-code">Mã giao dịch</label><input id="hb-wallet-filter-code" type="search" placeholder="Nhập mã giao dịch"></div>
      <div class="field"><label for="hb-wallet-filter-from">Từ ngày</label><input id="hb-wallet-filter-from" type="date"></div>
      <div class="field"><label for="hb-wallet-filter-to">Đến ngày</label><input id="hb-wallet-filter-to" type="date"></div>
      <button id="hb-wallet-history-reset" type="button" class="minor">Xóa lọc</button></div>
    <div id="hb-wallet-history-results" aria-live="polite"></div>
    <small class="muted">Hệ thống đang hiển thị các giao dịch gần nhất. Các giao dịch đang chờ xác nhận sẽ được liệt kê riêng ở mục bên dưới.</small>
  </section>`;
  const sidePanel=`<aside class="hb-wallet-side">
    <section class="panel hb-wallet-quick"><h3>Thao tác nhanh</h3>
      <button type="button" data-wallet-open="topup">Nạp tiền vào ví <span>›</span></button>
      <button type="button" data-wallet-open="deposit">Tham gia và đặt cọc <span>›</span></button>
      <button type="button" data-wallet-open="refund">Theo dõi hoàn cọc <span>›</span></button>
      <button type="button" data-wallet-open="order">Thanh toán đơn hàng <span>›</span></button></section>
    <section class="panel hb-wallet-bank-card"><h3>Tài khoản ngân hàng</h3><strong>${esc(bankName)}</strong>
      <span>${hiddenBankNumber}</span><span>${esc(bankOwner)}</span>
      <a href="#/account" class="minor">Chỉnh sửa trong hồ sơ</a></section>
  </aside>`;
  view.innerHTML=header('Ví & thanh toán','Quản lý số dư khả dụng, tiền đặt cọc và lịch sử giao dịch tài chính của bạn.')+
    `<div class="hb-wallet-dashboard"><div class="hb-wallet-main">${summary}${sidePanel}</div><div class="panel hb-wallet-workspace">${tabs}${topupTab}${depositTab}${refundTab}${orderTab}${bankTab}</div>
      <div class="hb-wallet-history-area">${historyPanel}${topupCard}${gatewayStatus}${adminCreditPanel}</div></div>
      <dialog class="hb-wallet-ledger-dialog" id="hb-wallet-ledger-dialog" aria-labelledby="hb-wallet-ledger-title"><div id="hb-wallet-ledger-detail"></div><button type="button" id="hb-wallet-ledger-close" class="minor">Đóng</button></dialog>`;
  const selectMethod=view.querySelector('#hb-wallet-method');
  const amountInput=view.querySelector('#hb-wallet-amount');
  const payReal=view.querySelector('#hb-wallet-real-action');
  const providerNote=view.querySelector('#hb-wallet-provider-note');
  const samplePreview=view.querySelector('#hb-wallet-demo-inline');
  let sampleCounter=0,sampleTransaction=null;
  function switchTab(name){
    view.querySelectorAll('[data-wallet-tab]').forEach(btn=>btn.setAttribute('aria-selected',String(btn.dataset.walletTab===name)));
    view.querySelectorAll('[data-wallet-content]').forEach(section=>{section.hidden=section.dataset.walletContent!==name;});
  }
  view.querySelectorAll('[data-wallet-tab]').forEach(btn=>btn.addEventListener('click',()=>switchTab(btn.dataset.walletTab)));
  view.querySelectorAll('[data-wallet-open]').forEach(btn=>btn.addEventListener('click',()=>{
    switchTab(btn.dataset.walletOpen);view.querySelector('.hb-wallet-workspace')?.scrollIntoView({behavior:'smooth',block:'start'});
  }));
  function updateMethod(){
    const code=selectMethod.value,method=methods[code];
    const usable=Boolean(method?.enabled)&&!(code==='BANK'&&activeTopupExists);
    payReal.disabled=!usable;
    providerNote.textContent=!method?'Chọn một phương thức để bắt đầu.'
      :code==='BANK'&&activeTopupExists?'Bạn đã có yêu cầu chuyển khoản đang xử lý. Hãy hoàn tất hoặc đối soát trước khi tạo yêu cầu mới.'
      :usable?`${method.name} đã được kết nối. Bạn có thể nạp tiền thật hoặc xem mẫu trước.`
      :`${method.name} chưa được kết nối với cổng thanh toán. Bạn vẫn có thể xem đầy đủ quy trình mẫu, không dùng tiền thật.`;
  }
  selectMethod.addEventListener('change',updateMethod);
  view.querySelectorAll('input[name="method-choice"]').forEach(radio=>radio.addEventListener('change',()=>{
    selectMethod.value=radio.value;updateMethod();
  }));
  view.querySelectorAll('[data-wallet-preset]').forEach(btn=>btn.addEventListener('click',()=>{
    amountInput.value=btn.dataset.walletPreset;view.querySelectorAll('[data-wallet-preset]').forEach(x=>x.classList.toggle('selected',x===btn));amountInput.focus();
  }));
  amountInput.addEventListener('input',()=>view.querySelectorAll('[data-wallet-preset]').forEach(x=>x.classList.toggle('selected',x.dataset.walletPreset===amountInput.value)));
  updateMethod();
  const validPayment=()=>{
    const method=selectMethod.value,amount=Number(amountInput.value);
    if(!methods[method]){notice('Vui lòng chọn phương thức thanh toán.',true);return null;}
    if(!Number.isSafeInteger(amount)||amount<=0){notice('Số tiền phải là số nguyên dương, tính bằng đồng.',true);return null;}
    return {method,amount};
  };
  const sampleDetails=tx=>`<div class="hb-pay-demo-receipt">
    <div><span>Phương thức</span><strong>${esc(methods[tx.method].name)}</strong></div>
    <div><span>Mã mẫu</span><strong>${esc(tx.code)}</strong></div>
    <div><span>Số tiền</span><strong class="hb-pay-demo-amount">${money(tx.amount)}</strong></div>
    <div><span>Mục đích</span><strong>Nạp tiền vào ví (mô phỏng)</strong></div></div>`;
  const samplePane=tx=>tx.method==='BANK'
    ? `<div class="hb-pay-demo-bank"><div class="hb-pay-demo-qrbox">QR MẪU<small>KHÔNG QUÉT</small></div><div><strong>Chuyển khoản ngân hàng (mô phỏng)</strong><p>Không cung cấp số tài khoản thật.</p><p>Nội dung mẫu: ${esc(tx.code)}</p></div></div>`
    : `<div class="hb-pay-demo-gateway"><span class="hb-pay-demo-brand ${tx.method.toLowerCase()}">${esc(tx.method==='MOMO'?'MoMo':'VNPay')}</span><div><strong>Cổng ${esc(methods[tx.method].name)} (mô phỏng)</strong><p>Không chuyển đến ứng dụng/cổng thanh toán thật.</p></div></div>`;
  const demoBanner='<div class="hb-pay-demo-watermark">MÔ PHỎNG – KHÔNG DÙNG TIỀN THẬT – KHÔNG CỘNG VÀO VÍ</div>';
  function sampleReview(tx){
    samplePreview.hidden=false;
    samplePreview.innerHTML=demoBanner+`<h4>Kiểm tra giao dịch mẫu</h4>${samplePane(tx)}${sampleDetails(tx)}
      <div class="hb-pay-demo-controls"><button type="button" class="action" data-wallet-sample="success">Giả lập thành công</button>
      <button type="button" class="minor" data-wallet-sample="failure">Giả lập thất bại</button>
      <button type="button" class="minor" data-wallet-sample="cancel">Hủy</button></div>`;
  }
  function sampleResult(tx,success){
    samplePreview.hidden=false;
    samplePreview.innerHTML=demoBanner+`<span class="hb-pay-demo-state ${success?'done':'failed'}">${success?'Đã mô phỏng thành công':'Đã mô phỏng thất bại'}</span>
      <h4>${success?'Thanh toán mẫu thành công':'Thanh toán mẫu không thành công'}</h4>${sampleDetails(tx)}
      <div class="hb-pay-demo-alert">Đây không phải giao dịch thật. Số dư, tiền cọc và lịch sử giao dịch trong cơ sở dữ liệu không thay đổi.</div>
      <div class="hb-pay-demo-controls"><button type="button" class="minor" data-wallet-sample="back">Quay lại</button>
        <button type="button" class="action" data-wallet-sample="reset">Tạo giao dịch mẫu khác</button></div>`;
  }
  view.querySelector('#hb-wallet-demo-action').addEventListener('click',()=>{
    const data=validPayment();if(!data)return;
    sampleTransaction={...data,code:`MAU-${String(++sampleCounter).padStart(4,'0')}`};
    sampleReview(sampleTransaction);
    samplePreview.scrollIntoView({behavior:'smooth',block:'nearest'});
  });
  samplePreview.addEventListener('click',ev=>{
    const button=ev.target.closest('button[data-wallet-sample]');if(!button||!sampleTransaction)return;
    const action=button.dataset.walletSample;
    if(action==='success'||action==='failure')sampleResult(sampleTransaction,action==='success');
    else if(action==='back')sampleReview(sampleTransaction);
    else if(action==='cancel'||action==='reset'){
      samplePreview.hidden=true;samplePreview.replaceChildren();sampleTransaction=null;
    }
  });
  // Actual payments retain existing secure signed gateway/SePay IPN behavior.
  view.querySelector('#hb-wallet-topup-form').addEventListener('submit',async ev=>{
    ev.preventDefault();const data=validPayment();if(!data)return;
    const method=methods[data.method];
    if(!method.enabled||(data.method==='BANK'&&activeTopupExists)){
      notice('Phương thức này chưa thể nạp tiền thật. Bạn có thể dùng nút Xem thanh toán mẫu.',true);return;
    }
    if(!window.confirm(`Xác nhận tạo yêu cầu nạp ${money(data.amount)} qua ${method.name}? Chỉ giao dịch được máy chủ xác minh mới cộng vào ví.`))return;
    payReal.disabled=true;
    try{
      if(data.method==='BANK'){
        activeTopup=await request('/wallet/topups',{method:'POST',body:{amount:data.amount},key:uuid()});
        notice('Đã tạo yêu cầu chuyển khoản. Chỉ thanh toán theo đúng mã QR do HueBid cung cấp.');
        await wallet();
      }else{
        const created=await request('/wallet/gateway-topups',{
          method:'POST',body:{provider:data.method,amount:data.amount},key:uuid()
        });
        const url=new URL(String(created.checkoutUrl||''));
        const validHost=(data.method==='VNPAY'&&url.hostname.endsWith('.vnpayment.vn'))||
          (data.method==='MOMO'&&(url.hostname==='momo.vn'||url.hostname.endsWith('.momo.vn')));
        if(url.protocol!=='https:'||!validHost)throw Error('Liên kết cổng thanh toán không hợp lệ.');
        notice('Đang chuyển đến cổng thanh toán. Số dư chỉ đổi sau xác minh hợp lệ.');
        window.location.assign(url.href);
      }
    }catch(err){notice(err.message,true);updateMethod();}
  });
  const historyResults=view.querySelector('#hb-wallet-history-results');
  const ledgerDialog=view.querySelector('#hb-wallet-ledger-dialog');
  const ledgerDetail=view.querySelector('#hb-wallet-ledger-detail');
  function localDay(raw){
    if(!raw)return '';
    const text=String(raw).trim();
    const date=new Date(/[zZ]|[+-]\d\d:\d\d$/.test(text)?text:text+'Z');
    if(!Number.isFinite(date.getTime()))return text.slice(0,10);
    const parts=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Ho_Chi_Minh',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(date);
    const v=Object.fromEntries(parts.map(p=>[p.type,p.value]));
    return `${v.year}-${v.month}-${v.day}`;
  }
  function renderHistory(){
    const type=view.querySelector('#hb-wallet-filter-type').value;
    const search=view.querySelector('#hb-wallet-filter-code').value.trim();
    const from=view.querySelector('#hb-wallet-filter-from').value;
    const to=view.querySelector('#hb-wallet-filter-to').value;
    if(from&&to&&from>to){historyResults.innerHTML='<div class="note error">Ngày bắt đầu phải trước hoặc bằng ngày kết thúc.</div>';return;}
    const matches=transactions.filter(t=>(type==='ALL'||String(t.LoaiGiaoDich)===type)
      &&(!search||String(t.MaSoGiaoDich).includes(search))
      &&(!from||localDay(t.NgayTao)>=from)&&(!to||localDay(t.NgayTao)<=to));
    historyResults.innerHTML=matches.length?`<div class="scroll"><table class="table hb-wallet-ledger-table"><thead><tr>
      <th>Mã</th><th>Loại giao dịch</th><th>Số tiền</th><th>Trạng thái</th><th>Thời gian</th><th>Chi tiết</th></tr></thead><tbody>
      ${matches.map(t=>`<tr><td>#${esc(t.MaSoGiaoDich)}</td><td>${esc(displayValue(t.LoaiGiaoDich))}</td>
        <td>${money(t.SoTien)}</td><td><span class="hb-wallet-recorded">Thành công</span></td>
        <td>${esc(stamp(t.NgayTao))}</td><td><button type="button" class="minor" data-wallet-ledger="${esc(t.MaSoGiaoDich)}">Xem</button></td></tr>`).join('')}
      </tbody></table></div>`:'<div class="empty">Không có giao dịch phù hợp với bộ lọc.</div>';
  }
  ['hb-wallet-filter-type','hb-wallet-filter-code','hb-wallet-filter-from','hb-wallet-filter-to'].forEach(id=>{
    const node=view.querySelector('#'+id);node.addEventListener(id==='hb-wallet-filter-code'?'input':'change',renderHistory);
  });
  view.querySelector('#hb-wallet-history-reset').addEventListener('click',()=>{
    ['hb-wallet-filter-code','hb-wallet-filter-from','hb-wallet-filter-to'].forEach(id=>view.querySelector('#'+id).value='');
    view.querySelector('#hb-wallet-filter-type').value='ALL';renderHistory();
  });
  historyResults.addEventListener('click',ev=>{
    const button=ev.target.closest('button[data-wallet-ledger]');if(!button)return;
    const row=transactions.find(t=>String(t.MaSoGiaoDich)===button.dataset.walletLedger);if(!row)return;
    ledgerDetail.innerHTML=`<h3 id="hb-wallet-ledger-title">Chi tiết giao dịch #${esc(row.MaSoGiaoDich)}</h3>
      ${pair('Loại giao dịch',row.LoaiGiaoDich)}${pair('Số tiền',money(row.SoTien))}${pair('Thời gian',stamp(row.NgayTao))}
      ${pair('Số dư khả dụng trước',money(row.SoDuKhaDungTruoc))}${pair('Số dư khả dụng sau',money(row.SoDuKhaDungSau))}
      ${pair('Tiền cọc giữ trước',money(row.SoDuKhoaTruoc))}${pair('Tiền cọc giữ sau',money(row.SoDuKhoaSau))}
      <p><span class="muted">Nội dung:</span> ${esc(row.NoiDung||'—')}</p>`;
    if(typeof ledgerDialog.showModal==='function')ledgerDialog.showModal();else ledgerDialog.setAttribute('open','');
  });
  view.querySelector('#hb-wallet-ledger-close').addEventListener('click',()=>ledgerDialog.close?.());
  renderHistory();
  view.querySelector('#refresh-gateway')?.addEventListener('click',async()=>{
    try{await wallet();}catch(err){notice(err.message,true);}
  });
  if(adminTestCreditReady){
    let pendingCreditSignature=null,pendingCreditKey=null;
    const targetSearch=view.querySelector('#credit-target-search');
    const targetSelect=view.querySelector('#credit-user-id');
    targetSearch?.addEventListener('change',async()=>{
      const q=targetSearch.value.trim();
      try{
        const previous=targetSelect.value;
        const matches=await request(`/wallet/admin/credit-targets?q=${encodeURIComponent(q)}`);
        if(disposed)return;
        targetSelect.innerHTML=matches.length
          ?creditTargetOptions(matches)
          :'<option value="">Không tìm thấy tài khoản ACTIVE phù hợp</option>';
        targetSelect.disabled=!matches.length;
        if(matches.some(u=>String(u.MaNguoiDung)===previous))targetSelect.value=previous;
      }catch(err){notice(err.message,true);}
    });
    const creditForm=view.querySelector('#admin-credit');
    creditForm?.addEventListener('submit',async ev=>{
      ev.preventDefault();
      const d=formdata(ev.target);
      const targetUserId=Number(d.targetUserId),amount=Number(d.amount),note=String(d.note||'').trim();
      if(!Number.isSafeInteger(targetUserId)||targetUserId<1){notice('Vui lòng chọn tài khoản nhận tiền hợp lệ.',true);return;}
      if(!Number.isSafeInteger(amount)||amount<=0){notice('Số tiền phải là số nguyên VND lớn hơn 0.',true);return;}
      if(!window.confirm(`Xác nhận cấp ${money(amount)} vào ví tài khoản #${targetUserId}? Không trừ tiền từ ví ADMIN. Giao dịch sẽ được ghi vào sổ cái.`))return;
      const signature=`${targetUserId}|${amount}|${note}`;
      if(signature!==pendingCreditSignature){
        pendingCreditSignature=signature;
        pendingCreditKey=uuid();
      }
      const button=ev.target.querySelector('button[type="submit"]');button.disabled=true;
      try{
        const result=await request('/wallet/admin/credit',{method:'POST',body:{targetUserId,amount,note},key:pendingCreditKey});
        pendingCreditSignature=null;pendingCreditKey=null;
        notice(`Đã cấp ${money(amount)} cho tài khoản #${targetUserId}. Mã giao dịch #${result.maGiaoDichThanhToan}.`);
        await wallet();
      }catch(err){notice(err.message,true);button.disabled=false;}
    });
    creditForm?.addEventListener('input',()=>{
      const d=formdata(creditForm);
      const signature=`${Number(d.targetUserId)}|${Number(d.amount)}|${String(d.note||'').trim()}`;
      if(signature!==pendingCreditSignature){pendingCreditSignature=null;pendingCreditKey=null;}
    });
  }
  view.querySelector('#copy-payment-code')?.addEventListener('click',async()=>{
    try{await navigator.clipboard.writeText(activeTopup.maNoiDungChuyenKhoan);notice('Đã sao chép nội dung chuyển khoản.');}
    catch{notice('Không thể sao chép tự động; vui lòng chọn và sao chép mã hiển thị.',true);}
  });
  view.querySelector('#refresh-payment')?.addEventListener('click',async()=>{
    try{
      activeTopup=await request(`/wallet/topups/${Number(activeTopup.maGiaoDichThanhToan)}`);
      await wallet();
    }catch(err){notice(err.message,true);}
  });
  if(qrReady&&activeTopup?.trangThai==='PENDING'){
    const transactionId=Number(activeTopup.maGiaoDichThanhToan);
    const poll=async()=>{
      if(disposed||page!=='wallet'||!activeTopup||Number(activeTopup.maGiaoDichThanhToan)!==transactionId)return;
      try{
        const latest=await request(`/wallet/topups/${transactionId}`);
        activeTopup=latest;
        if(latest.trangThai==='SUCCESS'){
          notice('Đã xác nhận chuyển khoản. Ví HueBid đã được cộng tiền.');
          await wallet();
          return;
        }
        if(latest.trangThai==='REVIEW'||latest.trangThai==='EXPIRED'){
          await wallet();
          return;
        }
      }catch(err){
        // Temporary network failure: keep polling without changing payment state.
      }
      walletPollTimer=setTimeout(poll,3000);
    };
    walletPollTimer=setTimeout(poll,3000);
  }
  if(!(qrReady&&activeTopup?.trangThai==='PENDING')&&latestGateway?.trangThai==='PENDING'){
    walletPollTimer=setTimeout(async()=>{
      if(disposed||page!=='wallet')return;
      try{await wallet();}catch{ /* retry on next manual refresh */ }
    },6000);
  }
}
async function orders(){
  const items=await request('/orders?page=0&size=100');if(disposed)return;
  const rows=Array.isArray(items)?items:(items.content||[]);
  const statusOf=o=>String(o.TrangThaiDonHang||'CREATED').toUpperCase();
  const paymentOf=o=>String(o.TrangThaiThanhToan||'UNPAID').toUpperCase();
  const isAdmin=host.getRoles().includes('ADMIN');
  const counts={
    all:rows.length,
    unpaid:rows.filter(o=>paymentOf(o)==='UNPAID').length,
    delivery:rows.filter(o=>['CONFIRMED','SHIPPED','DELIVERED'].includes(statusOf(o))).length,
    disputed:rows.filter(o=>statusOf(o)==='DISPUTED').length,
    completed:rows.filter(o=>statusOf(o)==='COMPLETED').length
  };
  view.innerHTML=header('Đơn hàng','Theo dõi thanh toán, giao nhận và kết quả đấu giá.')+
    `<div class="hb-order-summary-grid">
      <article class="hb-order-summary"><span>Tổng đơn hàng</span><strong>${counts.all}</strong></article>
      <article class="hb-order-summary"><span>Chờ thanh toán</span><strong>${counts.unpaid}</strong></article>
      <article class="hb-order-summary"><span>Đang giao nhận</span><strong>${counts.delivery}</strong></article>
      <article class="hb-order-summary"><span>Đang tranh chấp</span><strong>${counts.disputed}</strong></article>
      <article class="hb-order-summary"><span>Đã hoàn tất</span><strong>${counts.completed}</strong></article>
    </div>
    <section class="panel hb-order-toolbar">
      <div class="hb-order-filters">
        <div class="field"><label for="hb-order-search">Tìm đơn hàng</label><input id="hb-order-search" type="search" placeholder="Mã đơn hoặc tên tài sản"></div>
        <div class="field"><label for="hb-order-filter">Trạng thái</label>
          <select id="hb-order-filter">
            <option value="ALL">Tất cả đơn hàng</option>
            <option value="UNPAID">Chờ thanh toán</option>
            <option value="CONFIRMED">Đã thanh toán</option>
            <option value="DELIVERY">Đang giao nhận</option>
            <option value="DISPUTED">Đang tranh chấp</option>
            <option value="COMPLETED">Đã hoàn tất</option>
          </select>
        </div>
      </div>
      <div class="actionbar"><button id="hb-order-refresh" class="minor" type="button">Làm mới</button>
        ${isAdmin?'<a class="action" href="#/admin/orders">Quản lý đơn hàng</a><a class="minor" href="#/admin/disputes">Xử lý tranh chấp</a><a class="minor" href="#/admin/statistics">Thống kê hệ thống</a>':''}</div>
    </section>
    <div id="hb-order-cards" class="cards hb-order-card-list"></div>`;
  const target=view.querySelector('#hb-order-cards');
  const draw=()=>{
    const filter=view.querySelector('#hb-order-filter').value;
    const term=view.querySelector('#hb-order-search').value.trim().toLocaleLowerCase('vi');
    const selected=rows.filter(o=>{
      const st=statusOf(o),pay=paymentOf(o);
      const stateMatch=filter==='ALL'||
        (filter==='UNPAID'&&pay==='UNPAID')||
        (filter==='CONFIRMED'&&st==='CONFIRMED')||
        (filter==='DELIVERY'&&['CONFIRMED','SHIPPED','DELIVERED'].includes(st))||
        (filter==='DISPUTED'&&st==='DISPUTED')||
        (filter==='COMPLETED'&&st==='COMPLETED');
      const searchText=[o.MaDonHang,o.TenTaiSan,o.TenNguoiMua,o.TenNguoiBan].join(' ').toLocaleLowerCase('vi');
      return stateMatch&&(!term||searchText.includes(term));
    });
    target.innerHTML=selected.map(o=>{
      const id=Number(o.MaDonHang),assetId=Number(o.MaTaiSan),fileId=Number(o.MaAnhDaiDien||0);
      const image=fileId?`<img src="${API}/products/${assetId}/files/${fileId}" alt="${esc(o.TenTaiSan||'Hình ảnh tài sản')}" loading="lazy" onerror="this.remove()">`:'';
      const buyerLine=`<span>Người mua</span><strong>${esc(o.TenNguoiMua||('Tài khoản #'+o.MaNguoiMua))}</strong><small>${esc(o.SoDienThoaiNguoiMua||'Chưa cập nhật số điện thoại')}</small>`;
      const sellerLine=`<span>Người bán</span><strong>${esc(o.TenNguoiBan||('Tài khoản #'+o.MaNguoiBan))}</strong><small>${esc(o.SoDienThoaiNguoiBan||'Chưa cập nhật số điện thoại')}</small>`;
      const currentUserId=Number(host.getUserId?.()||0);
      const partyInfo=isAdmin?`<div class="hb-order-parties-mini">${buyerLine}${sellerLine}</div>`:
        `<div class="hb-order-parties-mini">${currentUserId===Number(o.MaNguoiMua)?sellerLine:
          currentUserId===Number(o.MaNguoiBan)?buyerLine:''}</div>`;
      return `<article class="tile hb-order-tile hb-order-card">
        <div class="hb-order-card-media">${image||'<span class="hb-order-image-placeholder" aria-hidden="true">H</span>'}</div>
        <div class="hb-order-card-body">
          <div class="hb-order-card-head"><span class="pill">${esc(displayValue(statusOf(o)))}</span><span class="muted small">Đơn hàng #${id}</span></div>
          <h3>${esc(o.TenTaiSan||'Tài sản đấu giá')}</h3>
          <div class="hb-order-card-values">
            <div>${pair('Giá trúng',money(o.GiaTrung))}</div>
            <div>${pair('Tiền cọc',money(o.TienCoc))}</div>
            <div>${pair('Còn phải trả',money(o.SoTienConLai))}</div>
            <div>${pair('Thanh toán',displayValue(paymentOf(o)))}</div>
          </div>
          ${isAdmin?partyInfo:`<div class="hb-order-party-line"><span>${Number(o.MaNguoiMua)===Number(host.getUserId?.())?'Người bán':'Người mua'}</span><strong>${esc(Number(o.MaNguoiMua)===Number(host.getUserId?.())?o.TenNguoiBan:o.TenNguoiMua)}</strong><small>${esc(Number(o.MaNguoiMua)===Number(host.getUserId?.())?(o.SoDienThoaiNguoiBan||''):(o.SoDienThoaiNguoiMua||''))}</small></div>`}
          ${o.HanThanhToan&&paymentOf(o)==='UNPAID'?`<p class="muted small">Hạn thanh toán: ${esc(stamp(o.HanThanhToan))}</p>`:''}
          <div class="actionbar"><button class="action" type="button" data-order="${id}">Xem chi tiết đơn hàng</button></div>
        </div>
      </article>`;
    }).join('')||'<div class="empty">Không có đơn hàng phù hợp với điều kiện tìm kiếm.</div>';
    target.querySelectorAll('[data-order]').forEach(b=>b.onclick=()=>host.navigate(`/orders/${Number(b.dataset.order)}`));
  };
  draw();
  view.querySelector('#hb-order-filter').addEventListener('change',draw);
  view.querySelector('#hb-order-search').addEventListener('input',draw);
  view.querySelector('#hb-order-refresh').addEventListener('click',()=>orders().catch(err=>notice(err.message,true)));
}
async function orderDetail(id){
 const [d,orderCapabilities]=await Promise.all([
   request(`/orders/${id}`),request('/orders/capabilities').catch(()=>({}))
 ]);if(disposed)return;
 const o=d.order;page='order-detail';detailId=id;
 const status=String(o.TrangThaiDonHang||'CREATED').toUpperCase();
 const paymentStatus=String(o.TrangThaiThanhToan||'UNPAID').toUpperCase();
 const paid=paymentStatus==='PAID';
 const buyer=Boolean(d.isBuyer),seller=Boolean(d.isSeller),isAdmin=Boolean(d.isAdmin);
 const walletInfo=buyer&&!paid?await request('/wallet').catch(()=>null):null;
 if(disposed)return;
 const due=Number(o.SoTienConLai||0),available=Number(walletInfo?.SoDuKhaDung||0);
 const canWalletPay=buyer&&status==='CREATED'&&!paid;
 const enoughBalance=!walletInfo||available>=due;
 const canShip=seller&&paid&&status==='CONFIRMED';
 const canMarkDelivered=seller&&status==='SHIPPED'&&Boolean(orderCapabilities.demoDeliveryEnabled);
 const canReceive=buyer&&status==='DELIVERED';
 const deliveredMs=o.NgayNhanHang?new Date(/[zZ]|[+-]\d\d:\d\d$/.test(String(o.NgayNhanHang))?o.NgayNhanHang:String(o.NgayNhanHang)+'Z').getTime():NaN;
 const withinDisputeWindow=Number.isFinite(deliveredMs)&&Date.now()<(deliveredMs+72*60*60*1000);
 const canDispute=(buyer||seller)&&paid&&status==='DELIVERED'&&withinDisputeWindow;
 const rated=(d.ratings||[]).some(r=>(buyer&&Number(r.MaNguoiDanhGia)===Number(o.MaNguoiMua))||
   (seller&&Number(r.MaNguoiDanhGia)===Number(o.MaNguoiBan)));
 const canRate=(buyer||seller)&&status==='COMPLETED'&&!rated;
 const stages=[['CREATED','Đơn hàng được tạo'],['CONFIRMED','Đã thanh toán'],['SHIPPED','Đang vận chuyển'],['DELIVERED','Đã giao hàng'],['COMPLETED','Hoàn tất']];
 const timelineStatus=status==='DISPUTED'?'DELIVERED':status;
 const index=stages.findIndex(([code])=>code===timelineStatus);
 const timeline=stages.map(([code,label],i)=>`<li class="${i<=index?'passed':''} ${code===timelineStatus?'current':''}"><span class="hb-stage-dot"></span><span>${esc(label)}</span></li>`).join('');
 const images=(d.imageFiles||[]).map(f=>`<img src="${API}/products/${Number(o.MaTaiSan)}/files/${Number(f.MaTepTaiSan)}"
    alt="${esc(d.productName||'Hình ảnh tài sản')}" loading="lazy" onerror="this.remove()">`).join('');
 const buyerInfo=d.buyerInfo||{},sellerInfo=d.sellerInfo||{};
 const partyCard=(title,info,showAddress=false)=>`<article class="hb-order-party-card">
   <span class="eyebrow">${esc(title)}</span><h4>${esc(info.HoTen||'Chưa cập nhật họ tên')}</h4>
   <p><span class="muted">Số điện thoại</span><strong>${esc(info.SoDienThoai||'Chưa cập nhật')}</strong></p>
   <p><span class="muted">Email</span><strong>${esc(info.Email||'Chưa cập nhật')}</strong></p>
   ${showAddress?`<p><span class="muted">Địa chỉ giao hàng</span><strong>${esc(info.DiaChiGiaoHang||'Chưa cập nhật địa chỉ giao hàng')}</strong></p>`:''}
   <small class="muted">Mã tài khoản #${Number(info.MaNguoiDung||0)}</small>
 </article>`;
 const shipping=(d.shipping||[]).map(v=>`<div class="hb-order-shipment">
    <strong>${esc(v.DonViVanChuyen||'Đơn vị vận chuyển')}</strong>
    <span>Mã vận đơn: ${esc(v.MaVanDon||'—')}</span>
    <small>${esc(displayValue(v.TrangThai))} · ${esc(stamp(v.NgayGui))}</small></div>`).join('')||'<p class="muted">Chưa có thông tin vận chuyển.</p>';
 const disputes=(d.disputes||[]).map(t=>`<article class="hb-order-dispute"><strong>Tranh chấp #${Number(t.MaTranhChap)} · ${esc(t.LoaiTranhChap)} · ${esc(displayValue(t.TrangThai))}</strong>
    <p>${esc(t.LyDo)}</p>${t.KetLuan?`<p class="muted">Kết luận: ${esc(t.KetLuan)}</p>`:''}
    <small>${esc(stamp(t.NgayTao))}</small></article>`).join('')||'<p class="muted">Chưa có tranh chấp.</p>';
 const shippingProofs=(d.shippingEvidence||[]).map(f=>`<button type="button" class="minor" data-order-proof="shipping" data-proof-id="${Number(f.MaBangChung)}">Tải bằng chứng giao hàng #${Number(f.MaBangChung)}</button>`).join('');
 const disputeProofs=(d.disputeEvidence||[]).map(f=>`<button type="button" class="minor" data-order-proof="dispute" data-proof-id="${Number(f.MaBangChungTranhChap)}">Tải bằng chứng tranh chấp #${Number(f.MaBangChungTranhChap)}</button>`).join('');
 const ratings=(d.ratings||[]).map(r=>`<div class="hb-order-rating"><strong>${'★'.repeat(Math.max(1,Math.min(5,Number(r.DiemSo)||1)))}</strong>
    <span>${esc(r.BinhLuan||'Không có bình luận')}</span><small>${esc(stamp(r.NgayTao))} · ${esc(r.TenNguoiDanhGia||('Tài khoản #'+Number(r.MaNguoiDanhGia)))}</small></div>`).join('')||'<p class="muted">Chưa có đánh giá.</p>';
 const payments=(d.payments||[]).map(p=>`<tr><td>#${Number(p.MaGiaoDichThanhToan)}</td><td>${esc(displayValue(p.LoaiGiaoDich))}</td>
   <td>${esc(displayValue(p.PhuongThucTT))}</td><td>${money(p.SoTien)}</td><td>${esc(displayValue(p.TrangThai))}</td><td>${esc(stamp(p.NgayTao))}</td></tr>`).join('')||'<tr><td colspan="6" class="muted">Chưa có giao dịch thanh toán.</td></tr>';
 const partyCards=isAdmin?partyCard('Người mua',buyerInfo,true)+partyCard('Người bán',sellerInfo):
   buyer?partyCard('Người bán',sellerInfo):partyCard('Người mua',buyerInfo,true);
 view.innerHTML=header(`Đơn hàng #${id}`,d.productName||'Thông tin đơn hàng đấu giá')+
 `<div class="hb-order-overview panel">
    <div class="hb-order-overview-main">
      <div class="hb-order-gallery">${images||'<div class="hb-order-image-placeholder large">H</div>'}</div>
      <div><span class="pill">${esc(displayValue(status))}</span>
        <h3>${esc(d.productName||'Tài sản đấu giá')}</h3>
        <p class="muted">Phiên đấu giá #${Number(o.MaPhien)} · ${buyer?'Bạn là người mua':seller?'Bạn là người bán':'Quản trị viên theo dõi'}</p>
        <p class="muted small">Ngày tạo đơn: ${esc(stamp(o.NgayTao))}</p>
        <a class="minor" href="#/auctions/${Number(o.MaPhien)}">Xem phiên đấu giá</a>
      </div>
    </div>
    <ol class="hb-order-steps">${timeline}</ol>
    ${status==='DISPUTED'?'<div class="notice warn">Đơn hàng đang tạm dừng hoàn tất để xử lý tranh chấp.</div>':''}
  </div>
 <div class="grid hb-order-grid">
  <section class="panel"><h3>Thông tin thanh toán</h3>
    ${pair('Giá trúng',money(o.GiaTrung))}${pair('Tiền cọc đã ghi nhận',money(o.TienCoc))}
    ${pair('Cần thanh toán thêm',money(o.SoTienConLai))}
    ${pair('Trạng thái thanh toán',displayValue(paymentStatus))}
    ${pair('Giải ngân cho người bán',o.TrangThaiGiaiNgan==='PENDING'?'Chờ đối soát':displayValue(o.TrangThaiGiaiNgan))}
    ${o.HanThanhToan?pair('Hạn thanh toán',stamp(o.HanThanhToan)):''}
    ${o.NgayNhanHang?pair('Ngày nhận hàng',stamp(o.NgayNhanHang)):''}
    ${o.NgayHoanTat?pair('Ngày hoàn tất',stamp(o.NgayHoanTat)):''}
    <div class="notice warn hb-order-financial-note">Việc hoàn tất đơn hàng không đồng nghĩa tiền đã giải ngân. Giải ngân chỉ được thực hiện sau khi có đối soát tài chính hợp lệ.</div>
    ${canWalletPay?`${walletInfo?`<div class="hb-order-wallet-balance"><span>Số dư khả dụng</span><strong>${money(available)}</strong></div>`:'<p class="muted small">Chưa tải được số dư ví. Hệ thống sẽ kiểm tra lại khi bạn thanh toán.</p>'}
      <a class="minor" href="#/wallet">Mở ví HueBid</a>
      <button id="hb-order-pay-wallet" class="action" type="button" ${enoughBalance?'':'disabled'}>Thanh toán số tiền còn lại bằng ví</button>
      ${walletInfo&&!enoughBalance?'<p class="notice warn">Số dư ví chưa đủ để thanh toán. Vui lòng nạp thêm tiền trước khi tiếp tục.</p>':''}`:''}
    ${canShip?`<h3>Gửi hàng cho người mua</h3>
      ${buyerInfo.DiaChiGiaoHang?`<div class="hb-order-address"><span>Địa chỉ giao hàng</span><strong>${esc(buyerInfo.DiaChiGiaoHang)}</strong></div>`:'<div class="notice warn">Người mua chưa cập nhật địa chỉ giao hàng trong hồ sơ cá nhân.</div>'}
      <form id="hb-order-ship" class="stack">
        ${input('trackingCode','Mã vận đơn')}${input('carrier','Đơn vị vận chuyển')}
        <div class="field"><label>Ảnh bằng chứng bàn giao (JPG/PNG, tối đa 10 MB)</label>
          <input name="evidence" type="file" accept="image/jpeg,image/png" required></div>
        <button class="action">Xác nhận bàn giao vận chuyển</button>
      </form>`:''}
    ${canMarkDelivered?'<button id="hb-order-delivered" class="minor" type="button">Xác nhận đã giao hàng</button>':''}
    ${seller&&status==='SHIPPED'&&!orderCapabilities.demoDeliveryEnabled?'<p class="muted small">Đơn vị vận chuyển chưa cập nhật trạng thái giao hàng.</p>':''}
    ${canReceive?'<button id="hb-order-received" class="action" type="button">Xác nhận đã nhận đủ hàng</button>':''}
    <h3>Lịch sử vận chuyển</h3>${shipping}
    ${shippingProofs?`<div class="hb-order-evidence">${shippingProofs}</div>`:''}
  </section>
  <section class="panel"><h3>Thông tin các bên</h3><div class="hb-order-party-grid">${partyCards}</div>
    <h3>Lịch sử thanh toán</h3><div class="scroll"><table class="table hb-order-payment-history">
      <thead><tr><th>Mã giao dịch</th><th>Nội dung</th><th>Phương thức</th><th>Số tiền</th><th>Trạng thái</th><th>Thời gian</th></tr></thead>
      <tbody>${payments}</tbody></table></div>
  </section>
  <section class="panel hb-order-dispute-panel"><h3>Tranh chấp và đánh giá</h3>
    <p class="muted small">Yêu cầu tranh chấp sẽ được quản trị viên xem xét. Đơn hàng đang tranh chấp không được tự động hoàn tất.</p>
    ${canDispute?`<form id="hb-order-dispute" class="stack">
      <div class="field"><label>Loại tranh chấp</label><select name="type" required>
        <option value="CHUA_NHAN_HANG">Chưa nhận được hàng</option>
        <option value="SAI_MO_TA">Tài sản không đúng mô tả</option>
        <option value="VAN_CHUYEN">Sự cố vận chuyển</option>
        <option value="KHAC">Khác</option></select></div>
      <div class="field"><label>Nội dung tranh chấp (tối thiểu 20 ký tự)</label><textarea name="reason" maxlength="4000" minlength="20" required></textarea></div>
      <div class="field"><label>Bằng chứng (JPG/PNG/PDF, tối đa 10 MB)</label>
        <input name="evidence" type="file" accept="image/jpeg,image/png,application/pdf" required></div>
      <button class="minor">Gửi yêu cầu tranh chấp</button></form>`:''}
    <h3>Lịch sử tranh chấp</h3>${disputes}
    ${disputeProofs?`<div class="hb-order-evidence">${disputeProofs}</div>`:''}
    ${isAdmin&&(d.disputes||[]).some(t=>!['RESOLVED','CLOSED'].includes(String(t.TrangThai)))?'<a class="action" href="#/admin/disputes">Mở trang xử lý tranh chấp riêng</a>':''}
    ${canRate?`<h3>Đánh giá giao dịch</h3><form id="hb-order-rating" class="stack">
      <div class="field"><label>Điểm đánh giá</label><select name="score" required>
        <option value="5">5 – Rất tốt</option><option value="4">4 – Tốt</option><option value="3">3 – Bình thường</option>
        <option value="2">2 – Chưa tốt</option><option value="1">1 – Rất kém</option></select></div>
      <div class="field"><label>Bình luận</label><textarea name="comment" maxlength="500"></textarea></div>
      <button class="minor">Gửi đánh giá</button></form>`:''}
    <h3>Đánh giá đã gửi</h3>${ratings}
  </section>
 </div>`;
 const commit=async(path,method='POST',body,idem)=>{
   try{await request(path,{method,body,key:idem});notice('Đã cập nhật đơn hàng thành công.');await orderDetail(id);}
   catch(err){
     const message=err.message==='Payment deadline expired'
       ?'Đã hết hạn thanh toán đơn hàng. Vui lòng liên hệ quản trị viên để được hỗ trợ.'
       :err.message==='Insufficient wallet funds'
         ?'Số dư ví khả dụng không đủ để thanh toán đơn hàng.'
         :err.message==='Winning deposit is not active'
           ?'Khoản tiền cọc của đơn hàng chưa ở trạng thái hợp lệ. Vui lòng liên hệ quản trị viên.'
           :err.message;
     notice(message,true);
   }
 };
 view.querySelector('#hb-order-pay-wallet')?.addEventListener('click',()=>{
   if(confirm('Xác nhận thanh toán số tiền còn lại bằng số dư ví HueBid?'))
     commit(`/wallet/orders/${id}/pay-wallet`,'POST',undefined,uuid());
 });
 view.querySelector('#hb-order-received')?.addEventListener('click',()=>{
   if(confirm('Bạn xác nhận đã nhận hàng đúng như thỏa thuận?'))commit(`/orders/${id}/received`);
 });
 view.querySelector('#hb-order-delivered')?.addEventListener('click',()=>{
   if(confirm('Xác nhận đơn vị vận chuyển đã giao hàng cho người mua?'))commit(`/orders/${id}/delivered`);
 });
 view.querySelector('#hb-order-ship')?.addEventListener('submit',ev=>{
   ev.preventDefault();if(confirm('Xác nhận thông tin bàn giao hàng hóa?'))
     commit(`/orders/${id}/ship`,'POST',new FormData(ev.target));
 });
 view.querySelector('#hb-order-dispute')?.addEventListener('submit',ev=>{
   ev.preventDefault();if(confirm('Đơn hàng sẽ tạm dừng hoàn tất để chờ giải quyết tranh chấp. Bạn muốn tiếp tục?'))
     commit(`/orders/${id}/disputes`,'POST',new FormData(ev.target));
 });
 view.querySelector('#hb-order-rating')?.addEventListener('submit',ev=>{
   ev.preventDefault();const f=formdata(ev.target);commit(`/orders/${id}/ratings`,'POST',{score:Number(f.score),comment:f.comment});
 });
 view.querySelectorAll('[data-order-proof]').forEach(btn=>btn.addEventListener('click',async()=>{
   const kind=btn.dataset.orderProof, proofId=Number(btn.dataset.proofId);
   if(!['shipping','dispute'].includes(kind)||!Number.isSafeInteger(proofId))return;
   try{
     const response=await fetch(`${API}/orders/${id}/evidence/${kind}/${proofId}`,{
       headers:{Authorization:`Bearer ${host.getToken()}`},cache:'no-store'
     });
     if(!response.ok)throw new Error(`Không thể tải bằng chứng (HTTP ${response.status})`);
     const blob=await response.blob(),url=URL.createObjectURL(blob);
     const ext=blob.type==='application/pdf'?'pdf':blob.type==='image/png'?'png':'jpg';
     const a=document.createElement('a');a.href=url;a.download=`bang-chung-${proofId}.${ext}`;
     document.body.append(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),15000);
   }catch(err){notice(err.message,true);}
 }));
}
async function adminOrders(){
  const [orders,stats]=await Promise.all([
    request('/orders?page=0&size=100'),
    request('/admin/statistics/overview').catch(()=>({}))
  ]);
  if(disposed)return;
  const orderRows=Array.isArray(orders)?orders:(orders.content||[]);
  const count=key=>orderRows.filter(o=>String(o.TrangThaiDonHang||'').toUpperCase()===key).length;
  const number=value=>new Intl.NumberFormat('vi-VN').format(Number(value)||0);
  view.innerHTML=header('Quản lý đơn hàng','Theo dõi các đơn hàng, thanh toán và giao nhận trên hệ thống.')+
    `<div class="actionbar">
      <a class="minor" href="#/admin">← Trung tâm quản trị</a>
      <a class="minor" href="#/admin/statistics">Thống kê hệ thống</a>
      <a class="minor" href="#/admin/disputes">Xử lý tranh chấp</a>
      <a class="minor" href="#/admin/auctions">Điều hành phiên đấu giá</a>
      <button class="action" id="hb-admin-order-refresh" type="button">Làm mới dữ liệu</button>
    </div>
    <div class="hb-order-summary-grid">
      <article class="hb-order-summary"><span>Tổng đơn hàng</span><strong>${number(stats.orderCount)}</strong></article>
      <article class="hb-order-summary"><span>Chờ thanh toán · 100 đơn gần nhất</span><strong>${orderRows.filter(o=>String(o.TrangThaiThanhToan||'').toUpperCase()==='UNPAID').length}</strong></article>
      <article class="hb-order-summary"><span>Đang vận chuyển · 100 đơn gần nhất</span><strong>${count('SHIPPED')}</strong></article>
      <article class="hb-order-summary"><span>Tranh chấp cần xử lý</span><strong>${number(stats.openDisputeCount)}</strong></article>
      <article class="hb-order-summary"><span>Đã hoàn tất · 100 đơn gần nhất</span><strong>${count('COMPLETED')}</strong></article>
    </div>
    <section class="panel hb-admin-order-panel">
      <div class="hb-auc-head"><div><h3>Danh sách đơn hàng</h3><p class="muted">Thông tin người mua, người bán, giá trúng, thanh toán và trạng thái hiện tại.</p></div>
        <div class="hb-auc-filters"><input id="hb-admin-order-search" type="search" placeholder="Mã đơn, tài sản hoặc người dùng">
          <select id="hb-admin-order-filter"><option value="">Tất cả trạng thái</option>
            <option value="CREATED">Mới tạo</option><option value="CONFIRMED">Đã thanh toán</option>
            <option value="SHIPPED">Đang vận chuyển</option><option value="DELIVERED">Đã giao hàng</option>
            <option value="DISPUTED">Đang tranh chấp</option><option value="COMPLETED">Hoàn tất</option></select>
        </div>
      </div>
      <div class="scroll"><table class="table hb-admin-order-table"><thead><tr>
        <th>Đơn hàng / tài sản</th><th>Người mua</th><th>Người bán</th><th>Giá trúng</th><th>Thanh toán</th><th>Trạng thái</th><th>Thao tác</th>
      </tr></thead><tbody id="hb-admin-order-rows"></tbody></table></div>
      <p class="muted small">Danh sách hiển thị tối đa 100 đơn hàng mới nhất. Số tổng đơn hàng và tranh chấp lấy từ thống kê toàn hệ thống.</p>
    </section>`;
  const orderTarget=view.querySelector('#hb-admin-order-rows');
  const paintOrders=()=>{
    const term=view.querySelector('#hb-admin-order-search').value.trim().toLocaleLowerCase('vi');
    const filter=view.querySelector('#hb-admin-order-filter').value;
    const selected=orderRows.filter(o=>{
      const text=[o.MaDonHang,o.TenTaiSan,o.TenNguoiMua,o.TenNguoiBan,o.SoDienThoaiNguoiMua,o.SoDienThoaiNguoiBan].join(' ').toLocaleLowerCase('vi');
      return (!filter||String(o.TrangThaiDonHang||'')===filter)&&(!term||text.includes(term));
    });
    orderTarget.innerHTML=selected.map(o=>`<tr>
      <td><div class="hb-admin-order-asset">
        ${Number(o.MaAnhDaiDien)?`<img src="${API}/products/${Number(o.MaTaiSan)}/files/${Number(o.MaAnhDaiDien)}" alt="" loading="lazy" onerror="this.remove()">`:''}
        <span><strong>#${Number(o.MaDonHang)} · ${esc(o.TenTaiSan||'Tài sản')}</strong><small class="muted">Phiên #${Number(o.MaPhien)}</small></span>
      </div></td>
      <td><strong>${esc(o.TenNguoiMua||'Chưa cập nhật')}</strong><small>${esc(o.SoDienThoaiNguoiMua||'—')}</small></td>
      <td><strong>${esc(o.TenNguoiBan||'Chưa cập nhật')}</strong><small>${esc(o.SoDienThoaiNguoiBan||'—')}</small></td>
      <td>${money(o.GiaTrung)}</td><td>${esc(displayValue(o.TrangThaiThanhToan))}</td>
      <td><span class="pill">${esc(displayValue(o.TrangThaiDonHang))}</span></td>
      <td><a class="minor" href="#/orders/${Number(o.MaDonHang)}">Mở hồ sơ</a></td>
    </tr>`).join('')||'<tr><td colspan="7"><div class="empty">Không có đơn hàng phù hợp.</div></td></tr>';
  };
  paintOrders();
  view.querySelector('#hb-admin-order-search').addEventListener('input',paintOrders);
  view.querySelector('#hb-admin-order-filter').addEventListener('change',paintOrders);
  view.querySelector('#hb-admin-order-refresh').addEventListener('click',()=>adminOrders().catch(err=>notice(err.message,true)));
}

async function adminStatistics(){
  const stats=await request('/admin/statistics/overview');
  if(disposed)return;
  const number=value=>new Intl.NumberFormat('vi-VN').format(Number(value)||0);
  const cards=[
    ['userCount','Tài khoản','Tổng số tài khoản đã được tạo','account'],
    ['productCount','Tài sản','Tổng số tài sản trong hệ thống','package'],
    ['productReviewCount','Yêu cầu chờ duyệt','Yêu cầu niêm yết đang chờ kiểm duyệt','clipboard'],
    ['liveAuctionCount','Phiên đang diễn ra','Các phiên có trạng thái đang diễn ra','gavel'],
    ['orderCount','Đơn hàng','Tổng số đơn hàng đã được tạo','shopping-bag'],
    ['openDisputeCount','Tranh chấp cần xử lý','Tranh chấp chưa có kết luận cuối cùng','alert']
  ];
  view.innerHTML=header('TRUNG TÂM QUẢN TRỊ','Thống kê hệ thống','Tổng quan dữ liệu vận hành được truy vấn trực tiếp từ cơ sở dữ liệu HueBid.')+
    `<div class="actionbar">
      <a class="minor" href="#/admin">← Trung tâm quản trị</a>
      <button class="action" id="hb-admin-stats-refresh" type="button">Làm mới số liệu</button>
    </div>
    <div class="hb-admin-stat-grid">${cards.map(([key,label,desc])=>`<article class="hb-admin-stat-card">
      <span>${esc(label)}</span><strong>${number(stats[key])}</strong><small>${esc(desc)}</small>
    </article>`).join('')}</div>
    <section class="panel hb-admin-shortcuts"><h3>Truy cập chức năng quản trị</h3><div class="hb-admin-shortcut-grid">
      <a class="hb-admin-shortcut" href="#/admin">Kiểm duyệt tài sản <span>→</span></a>
      <a class="hb-admin-shortcut" href="#/admin/ekyc">Duyệt xác minh danh tính <span>→</span></a>
      <a class="hb-admin-shortcut" href="#/admin/auctions">Điều hành phiên đấu giá <span>→</span></a>
      <a class="hb-admin-shortcut" href="#/admin/orders">Quản lý đơn hàng <span>→</span></a>
      <a class="hb-admin-shortcut" href="#/admin/disputes">Xử lý tranh chấp <span>→</span></a>
      <a class="hb-admin-shortcut" href="#/admin/finance">Quản lý ví và giao dịch <span>→</span></a>
      <a class="hb-admin-shortcut" href="#/admin/accounts">Quản lý người dùng <span>→</span></a>
    </div></section>
    <p class="muted small hb-admin-stats-note">Số liệu phản ánh dữ liệu hiện có tại thời điểm tải trang. Nhấn “Làm mới số liệu” để truy vấn lại.</p>`;
  view.querySelector('#hb-admin-stats-refresh').addEventListener('click',()=>adminStatistics().catch(err=>notice(err.message,true)));
}

async function adminDisputes(){
  const data=await request('/orders/admin/disputes?page=0&size=100');
  if(disposed)return;
  const rows=Array.isArray(data)?data:(data.content||[]);
  const stateOf=d=>String(d.TrangThai||'').toUpperCase();
  const active=rows.filter(d=>!['RESOLVED','CLOSED'].includes(stateOf(d)));
  const count=state=>rows.filter(d=>stateOf(d)===state).length;
  view.innerHTML=header('QUẢN TRỊ / ĐƠN HÀNG','Xử lý tranh chấp','Tiếp nhận, kiểm tra nội dung và bằng chứng, sau đó lưu kết luận cho từng tranh chấp.')+
    `<div class="actionbar">
      <a class="minor" href="#/admin">← Trung tâm quản trị</a>
      <a class="minor" href="#/admin/statistics">Thống kê hệ thống</a>
      <a class="minor" href="#/admin/orders">Quản lý đơn hàng</a>
      <button class="action" id="hb-admin-disputes-refresh" type="button">Làm mới dữ liệu</button>
    </div>
    <div class="hb-order-summary-grid hb-admin-dispute-summary">
      <article class="hb-order-summary"><span>Tổng tranh chấp</span><strong>${rows.length}</strong></article>
      <article class="hb-order-summary"><span>Chưa có kết luận</span><strong>${active.length}</strong></article>
      <article class="hb-order-summary"><span>Đang mở</span><strong>${count('OPEN')}</strong></article>
      <article class="hb-order-summary"><span>Đang xác minh</span><strong>${count('VERIFYING')}</strong></article>
      <article class="hb-order-summary"><span>Đã có kết luận</span><strong>${count('RESOLVED')+count('CLOSED')}</strong></article>
    </div>
    <section class="panel hb-admin-dispute-panel">
      <div class="hb-auc-head"><div><h3>Danh sách tranh chấp</h3><p class="muted">Ưu tiên các hồ sơ chưa có kết luận. Mở từng hồ sơ để xem đơn hàng và bằng chứng.</p></div>
        <div class="hb-auc-filters"><input id="hb-admin-dispute-search" type="search" placeholder="Mã tranh chấp, đơn hàng, tài sản hoặc người dùng">
          <select id="hb-admin-dispute-filter" aria-label="Lọc trạng thái tranh chấp">
            <option value="ACTIVE">Chưa có kết luận</option><option value="OPEN">Đang mở</option>
            <option value="VERIFYING">Đang xác minh</option><option value="NEED_INFO">Chờ bổ sung</option>
            <option value="RESOLVED">Đã có kết luận</option><option value="CLOSED">Đã đóng</option><option value="ALL">Tất cả</option>
          </select>
        </div>
      </div>
      <div class="scroll"><table class="table hb-admin-dispute-table"><thead><tr>
        <th>Mã tranh chấp</th><th>Đơn hàng / tài sản</th><th>Người gửi</th><th>Bên liên quan</th><th>Nội dung</th><th>Bằng chứng</th><th>Trạng thái</th><th>Thao tác</th>
      </tr></thead><tbody id="hb-admin-dispute-rows"></tbody></table></div>
      <p class="muted small">Hiển thị tối đa 100 tranh chấp gần nhất. Danh sách được sắp xếp để hồ sơ chưa có kết luận xuất hiện trước.</p>
    </section>`;
  const target=view.querySelector('#hb-admin-dispute-rows');
  const paint=()=>{
    const filter=view.querySelector('#hb-admin-dispute-filter').value;
    const term=view.querySelector('#hb-admin-dispute-search').value.trim().toLocaleLowerCase('vi');
    const selected=rows.filter(d=>{
      const state=stateOf(d);
      const stateMatch=filter==='ALL'||(filter==='ACTIVE'?!['RESOLVED','CLOSED'].includes(state):state===filter);
      const text=[d.MaTranhChap,d.MaDonHang,d.TenTaiSan,d.TenNguoiMua,d.TenNguoiBan,d.SoDienThoaiNguoiMua,d.SoDienThoaiNguoiBan,d.LyDo,d.LoaiTranhChap].join(' ').toLocaleLowerCase('vi');
      return stateMatch&&(!term||text.includes(term));
    });
    target.innerHTML=selected.map(d=>{
      const requesterIsBuyer=Number(d.MaNguoiMoTranhChap)===Number(d.MaNguoiMua);
      const requesterName=requesterIsBuyer?d.TenNguoiMua:d.TenNguoiBan;
      const requesterPhone=requesterIsBuyer?d.SoDienThoaiNguoiMua:d.SoDienThoaiNguoiBan;
      const otherName=requesterIsBuyer?d.TenNguoiBan:d.TenNguoiMua;
      const otherPhone=requesterIsBuyer?d.SoDienThoaiNguoiBan:d.SoDienThoaiNguoiMua;
      return `<tr>
        <td><strong>#${Number(d.MaTranhChap)}</strong><small>${esc(stamp(d.NgayTao))}</small></td>
        <td><strong>#${Number(d.MaDonHang)} · ${esc(d.TenTaiSan||'Tài sản')}</strong><small>${money(d.GiaTrung)}</small></td>
        <td><strong>${esc(requesterName||'Chưa cập nhật')}</strong><small>${esc(requesterPhone||'—')}</small></td>
        <td><strong>${esc(otherName||'Chưa cập nhật')}</strong><small>${esc(otherPhone||'—')}</small></td>
        <td class="hb-admin-dispute-reason"><strong>${esc(displayValue(d.LoaiTranhChap))}</strong><small>${esc(d.LyDo||'')}</small></td>
        <td>${Number(d.SoBangChung||0)} tệp</td>
        <td><span class="pill">${esc(displayValue(d.TrangThai))}</span></td>
        <td><a class="action" href="#/admin/disputes/${Number(d.MaTranhChap)}">Mở hồ sơ</a></td>
      </tr>`;
    }).join('')||'<tr><td colspan="8"><div class="empty">Không có tranh chấp phù hợp.</div></td></tr>';
  };
  paint();
  view.querySelector('#hb-admin-dispute-search').addEventListener('input',paint);
  view.querySelector('#hb-admin-dispute-filter').addEventListener('change',paint);
  view.querySelector('#hb-admin-disputes-refresh').addEventListener('click',()=>adminDisputes().catch(err=>notice(err.message,true)));
}

async function adminDisputeDetail(disputeId){
  const data=await request('/orders/admin/disputes?page=0&size=100');
  const rows=Array.isArray(data)?data:(data.content||[]);
  const dispute=rows.find(d=>Number(d.MaTranhChap)===Number(disputeId));
  if(!dispute)throw new Error('Không tìm thấy tranh chấp trong 100 hồ sơ gần nhất. Hãy quay lại danh sách và làm mới.');
  const orderId=Number(dispute.MaDonHang);
  const detail=await request(`/orders/${orderId}`);
  if(disposed)return;
  const order=detail.order||{};
  const current=(detail.disputes||[]).find(d=>Number(d.MaTranhChap)===Number(disputeId))||dispute;
  const evidence=(detail.disputeEvidence||[]).filter(f=>Number(f.MaTranhChap)===Number(disputeId));
  const resolved=['RESOLVED','CLOSED'].includes(String(current.TrangThai||'').toUpperCase());
  const buyer=detail.buyerInfo||{},seller=detail.sellerInfo||{};
  const party=(label,p)=>`<article class="hb-order-party-card"><span class="eyebrow">${label}</span><h4>${esc(p.HoTen||'Chưa cập nhật')}</h4><p><span>Số điện thoại</span><strong>${esc(p.SoDienThoai||'—')}</strong></p><p><span>Email</span><strong>${esc(p.Email||'—')}</strong></p><p><span>Mã tài khoản</span><strong>#${Number(p.MaNguoiDung||0)}</strong></p></article>`;
  view.innerHTML=header('QUẢN TRỊ / XỬ LÝ TRANH CHẤP',`Hồ sơ tranh chấp #${Number(disputeId)}`,detail.productName||'Thông tin đơn hàng liên quan')+
    `<div class="actionbar"><a class="minor" href="#/admin/disputes">← Danh sách tranh chấp</a><a class="minor" href="#/orders/${orderId}">Mở hồ sơ đơn hàng</a></div>
    <div class="hb-admin-dispute-detail-grid">
      <section class="panel"><div class="hb-admin-dispute-title"><div><span class="eyebrow">TRANH CHẤP #${Number(disputeId)}</span><h3>${esc(displayValue(current.LoaiTranhChap))}</h3></div><span class="pill">${esc(displayValue(current.TrangThai))}</span></div>
        <div class="kv"><span>Mã đơn hàng</span><strong>#${orderId}</strong></div>
        <div class="kv"><span>Tài sản</span><strong>${esc(detail.productName||'Tài sản đấu giá')}</strong></div>
        <div class="kv"><span>Giá trúng</span><strong>${money(order.GiaTrung)}</strong></div>
        <div class="kv"><span>Trạng thái đơn hàng</span><strong>${esc(displayValue(order.TrangThaiDonHang))}</strong></div>
        <div class="kv"><span>Trạng thái thanh toán</span><strong>${esc(displayValue(order.TrangThaiThanhToan))}</strong></div>
        <div class="kv"><span>Ngày gửi yêu cầu</span><strong>${esc(stamp(current.NgayTao))}</strong></div>
        <h3>Nội dung người dùng gửi</h3><div class="hb-admin-dispute-description">${esc(current.LyDo||'Không có nội dung.')}</div>
        ${current.KetLuan?`<h3>Kết luận đã lưu</h3><div class="hb-admin-dispute-description">${esc(current.KetLuan)}</div>`:''}
      </section>
      <section class="panel"><h3>Thông tin các bên</h3><div class="hb-order-party-grid">${party('Người mua',buyer)}${party('Người bán',seller)}</div>
        <h3>Bằng chứng đính kèm (${evidence.length})</h3>
        <div class="hb-order-evidence">${evidence.map(f=>`<button type="button" class="minor" data-admin-dispute-proof="${Number(f.MaBangChungTranhChap)}">Tải bằng chứng #${Number(f.MaBangChungTranhChap)} · ${esc(String(f.LoaiMIME||'Tệp').toUpperCase())}</button>`).join('')||'<span class="muted">Chưa có bằng chứng đính kèm.</span>'}</div>
        ${!resolved?`<form id="hb-admin-dispute-resolution" class="stack hb-admin-resolution"><h3>Ghi nhận kết luận xử lý</h3><p class="muted small">Kết luận tối thiểu 50 ký tự. Việc lưu kết luận không tự động hoàn tiền hoặc giải ngân; phần tài chính được đối soát riêng.</p><div class="field"><label for="hb-admin-dispute-conclusion">Kết luận của quản trị viên</label><textarea id="hb-admin-dispute-conclusion" name="conclusion" minlength="50" maxlength="4000" required placeholder="Nêu rõ nội dung đã kiểm tra, căn cứ bằng chứng và kết luận xử lý…"></textarea></div><button class="action" type="submit">Lưu kết luận tranh chấp</button></form>`:''}
      </section>
    </div>`;
  view.querySelectorAll('[data-admin-dispute-proof]').forEach(button=>button.addEventListener('click',async()=>{
    const proofId=Number(button.dataset.adminDisputeProof);
    try{
      const response=await fetch(`${API}/orders/${orderId}/evidence/dispute/${proofId}`,{headers:{Authorization:`Bearer ${host.getToken()}`},cache:'no-store'});
      if(!response.ok)throw new Error(`Không thể tải bằng chứng (HTTP ${response.status})`);
      const blob=await response.blob(),url=URL.createObjectURL(blob);
      const ext=blob.type==='application/pdf'?'pdf':blob.type==='image/png'?'png':'jpg';
      const a=document.createElement('a');a.href=url;a.download=`tranh-chap-${disputeId}-bang-chung-${proofId}.${ext}`;document.body.append(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),15000);
    }catch(error){notice(error.message,true);}
  }));
  view.querySelector('#hb-admin-dispute-resolution')?.addEventListener('submit',async event=>{
    event.preventDefault();
    const conclusion=String(new FormData(event.currentTarget).get('conclusion')||'').trim();
    if(conclusion.length<50){notice('Kết luận phải có ít nhất 50 ký tự.',true);return;}
    if(!confirm('Xác nhận lưu kết luận cho tranh chấp này? Việc lưu kết luận không tự động hoàn tiền.'))return;
    const button=event.currentTarget.querySelector('button[type="submit"]');button.disabled=true;
    try{
      await request(`/orders/disputes/${Number(disputeId)}/resolve`,{method:'POST',body:{conclusion}});
      notice('Đã lưu kết luận tranh chấp.');host.navigate('/admin/disputes');
    }catch(error){notice(error.message,true);button.disabled=false;}
  });
}
async function notifications(){
 const inbox=await request('/notifications?size=50');if(disposed)return;
 const items=Array.isArray(inbox.content)?inbox.content:[];
 view.innerHTML=header('Thông báo',`${inbox.unreadCount||0} thông báo chưa đọc`)+
  `<div class="actionbar"><button id="hb-read-all" class="minor">Đánh dấu tất cả đã đọc</button></div>
   <div class="stack hb-notification-page">${items.map(n=>`<article class="tile ${n.DaDoc?'':'hb-notification-unread'}">
       <span class="pill">${esc(displayValue(n.LoaiThongBao))}</span>
       <h3>${esc(n.TieuDe)}</h3><p>${esc(n.NoiDung)}</p><small class="muted">${esc(stamp(n.TaoLuc))}</small>
       <div class="actionbar"><button type="button" class="minor" data-read="${Number(n.MaThongBao)}" data-route="${esc(safeRoute(n.DuongDanLienKet))}">
         ${n.DaDoc?'Xem chi tiết':'Đọc và xem chi tiết'}</button></div>
     </article>`).join('')||'<div class="empty">Bạn chưa có thông báo.</div>'}</div>`;
 const go=async btn=>{
   try{await request(`/notifications/${Number(btn.dataset.read)}/read`,{method:'PUT'});}catch{}
   const route=safeRoute(btn.dataset.route);if(route==='#/notifications'){await notifications();return;}
   location.hash=route;
 };
 view.querySelectorAll('[data-read]').forEach(b=>b.addEventListener('click',()=>go(b)));
 view.querySelector('#hb-read-all')?.addEventListener('click',async()=>{
   try{await request('/notifications/read-all',{method:'PUT'});await notifications();}
   catch(err){notice(err.message,true);}
 });
}
const safeRoute=r=>/^#\/(?:orders(?:\/\d+)?|auctions(?:\/\d+)?|seller\/reviews|admin(?:\/.*)?|wallet|notifications)$/.test(String(r||''))?r:'#/notifications';
/** SNS-UC01/02: public search with validated server-side filters and paging. */
async function search(){
  view.innerHTML=header('Tìm kiếm tài sản đấu giá', 'Tra cứu và lọc nhanh các tài sản đang niêm yết theo danh mục, khu vực, khoảng giá và thời gian đấu giá.')+
    `<form id="search-form" class="panel stack">
      <div class="formgrid">${input('q','Từ khóa tìm kiếm','text',false)}
        <div class="field"><label for="search-category">Danh mục tài sản</label><select id="search-category" name="category"><option value="">Tất cả danh mục</option></select></div>
        ${input('location','Địa điểm','text',false)}
        <div class="field"><label>Trạng thái phiên</label><select name="status"><option value="">Tất cả</option><option value="UPCOMING">Sắp diễn ra</option><option value="ONGOING">Đang diễn ra</option><option value="PAUSED">Tạm dừng</option><option value="ENDED">Đã kết thúc</option><option value="CANCELED">Đã hủy</option></select></div>
        ${input('minPrice','Giá tối thiểu (VND)','number',false)}
        ${input('maxPrice','Giá tối đa (VND)','number',false)}
        ${input('startDate','Phiên bắt đầu từ ngày','date',false)}
        ${input('endDate','Đến ngày','date',false)}
        <div class="field"><label>Sắp xếp</label><select name="sort"><option value="NEWEST">Mới nhất</option><option value="PRICE_ASC">Giá tăng dần</option><option value="PRICE_DESC">Giá giảm dần</option><option value="UPCOMING">Sắp diễn ra</option></select></div>
      </div><div class="actionbar"><button class="action" type="submit">Tìm kiếm và lọc</button><button class="minor" type="reset" id="hb-search-reset">Xóa bộ lọc</button></div>
    </form><div id="search-result" aria-live="polite">Đang tải sản phẩm…</div>
    <div class="hb-search-paging" id="search-paging" hidden><button type="button" class="minor" id="search-prev">← Trước</button><span id="search-page-label">Trang 1</span><button type="button" class="minor" id="search-next">Tiếp →</button></div>`;
  const form=view.querySelector('#search-form');
  const result=view.querySelector('#search-result');
  const paging=view.querySelector('#search-paging');
  let currentPage=0,hasMore=false;
  try{
    const categories=await request('/product-categories/public',{auth:false});
    if(disposed)return;
    view.querySelector('#search-category').innerHTML='<option value="">Tất cả danh mục</option>'+(
      Array.isArray(categories)?categories:[]).map(c=>`<option value="${esc(c.maDanhMuc)}">${esc(c.tenDayDu)} · ${categoryPrefixLabel(c.maTienTo)}</option>`).join('');
  }catch(err){if(!disposed)notice('Không tải được danh mục tài sản: '+err.message,true);}
  const load=async()=>{
    const d=formdata(form);const params=new URLSearchParams({page:String(currentPage),size:'10'});
    for(const [key,value] of Object.entries(d)) if(String(value).trim()!=='')params.set(key,String(value).trim());
    if(d.q?.trim().length>100||d.location?.trim().length>100){notice('Từ khóa và địa điểm tối đa 100 ký tự.',true);return;}
    if((d.minPrice&&Number(d.minPrice)<0)||(d.maxPrice&&Number(d.maxPrice)<0)||
       (d.minPrice!==''&&d.maxPrice!==''&&Number(d.minPrice)>Number(d.maxPrice))){notice('Khoảng giá không hợp lệ.',true);return;}
    if(d.startDate&&d.endDate&&d.startDate>d.endDate){notice('Ngày bắt đầu không được lớn hơn ngày kết thúc.',true);return;}
    result.textContent='Đang tải kết quả…';
    try{
      const rows=await request('/search/products/advanced?'+params.toString(),{auth:false});
      if(disposed)return;
      hasMore=rows.length===10;
      result.innerHTML=rows.length?`<div class="scroll"><table class="table"><thead><tr><th>Mã</th><th>Tài sản</th><th>Danh mục</th><th>Địa điểm</th><th>Giá khởi điểm</th><th>Phiên</th><th>Thao tác</th></tr></thead><tbody>
        ${rows.map(r=>`<tr><td>#${esc(r.MaTaiSan)}</td><td>${esc(r.TenTaiSan)}</td><td>${esc(r.TenDanhMuc)}</td><td>${esc(r.DiaDiemTaiSan||'—')}</td><td>${money(r.GiaKhoiDiem)}</td><td>${r.TrangThaiPhien?esc(displayValue(r.TrangThaiPhien)):'Chưa có phiên'}</td><td><a class="minor" href="#/product/${Number(r.MaTaiSan)}">Chi tiết</a>${r.MaPhien?` <a class="minor" href="#/auctions/${Number(r.MaPhien)}">Vào phiên</a>`:''}</td></tr>`).join('')}
        </tbody></table></div>`:'<div class="empty">Không có tài sản phù hợp bộ lọc. Hãy thử điều kiện khác.</div>';
      paging.hidden=!rows.length && currentPage===0;
      view.querySelector('#search-page-label').textContent='Trang '+(currentPage+1);
      view.querySelector('#search-prev').disabled=currentPage===0;
      view.querySelector('#search-next').disabled=!hasMore;
    }catch(err){result.innerHTML=`<div class="note error">${esc(err.message)}</div>`;paging.hidden=true;}
  };
  form.onsubmit=ev=>{ev.preventDefault();currentPage=0;load();};
  view.querySelector('#search-prev').onclick=()=>{if(currentPage>0){currentPage--;load();}};
  view.querySelector('#search-next').onclick=()=>{if(hasMore){currentPage++;load();}};
  view.querySelector('#hb-search-reset').onclick=()=>{currentPage=0;setTimeout(load,0);};
  await load();
}
/** PAY-UC07: true SQL Server wallet, hold, transaction and ledger inspection (no balance mutation). */
async function financeAdmin(){
  const sections=[['wallets','Ví người dùng'],['transactions','Giao dịch thanh toán'],['holds','Tiền cọc đang giữ'],['ledger','Sổ cái ví']];
  const fields={
    wallets:[['MaVi','Mã ví'],['MaNguoiDung','Người dùng'],['HoTen','Họ tên'],['Email','Email'],['SoDienThoai','SĐT'],['SoDuKhaDung','Khả dụng (VND)'],['SoDuBiKhoa','Đang giữ (VND)'],['TrangThai','Trạng thái']],
    transactions:[['MaGiaoDichThanhToan','Mã GD'],['MaVi','Mã ví'],['LoaiGiaoDich','Loại'],['PhuongThucTT','Phương thức'],['SoTien','Số tiền'],['TrangThai','Trạng thái'],['MaGiaoDichCong','Mã cổng'],['NgayTao','Ngày tạo']],
    holds:[['MaKhoanKhoa','Mã cọc'],['MaNguoiDung','Người dùng'],['MaPhien','Mã phiên'],['SoTienDatCoc','Số tiền'],['TrangThai','Trạng thái'],['NgayTao','Ngày tạo']],
    ledger:[['MaSoGiaoDich','Mã sổ'],['MaVi','Mã ví'],['LoaiGiaoDich','Loại'],['SoTien','Số tiền'],['SoDuKhaDungTruoc','Số dư trước'],['SoDuKhaDungSau','Số dư sau'],['NgayTao','Ngày tạo']]
  };
  view.innerHTML=header('Quản lý Ví & giao dịch tài chính',
    'PAY-UC07 · Dữ liệu thật được truy vấn trực tiếp từ SQL Server; trang này chỉ xem, không cộng tiền hoặc đối soát giả.')+
    `<div class="actionbar"><a class="minor" href="#/admin/auctions">← Điều hành phiên</a><a class="minor" href="#/wallet">Ví của tôi</a></div>
    <div class="hb-finance-tabs">${sections.map(([key,label],i)=>`<button type="button" class="minor ${i?'':'active'}" data-finance-tab="${key}">${label}</button>`).join('')}</div>
    <form id="hb-finance-filter" class="panel formgrid"><div class="field"><label>Tìm mã / Email / SĐT</label><input name="q" placeholder="Có thể bỏ trống" maxlength="100"></div><div class="field"><label>Trạng thái giao dịch (nếu có)</label><input name="status" placeholder="VD: PENDING, SUCCESS" maxlength="30"></div><button class="action">Lọc dữ liệu</button></form>
    <div class="panel"><h3 id="hb-finance-title">Ví người dùng</h3><p class="muted">Dữ liệu thực, không mô phỏng. Đối soát tự động và sửa cấu hình tài chính được triển khai riêng sau khi chốt quy tắc an toàn.</p><div id="hb-finance-data" aria-live="polite">Đang tải…</div><div class="hb-search-paging" id="hb-finance-paging"><button class="minor" id="hb-finance-prev" type="button">← Trước</button><span id="hb-finance-page">Trang 1</span><button class="minor" id="hb-finance-next" type="button">Tiếp →</button></div></div>`;
  let selected='wallets',currentPage=0,hasMore=false;
  const panel=view.querySelector('#hb-finance-data');
  const filter=view.querySelector('#hb-finance-filter');
  const load=async()=>{
    const d=formdata(filter);
    const params=new URLSearchParams({page:String(currentPage),size:'25'});
    if(['wallets','transactions'].includes(selected)&&d.q)params.set('q',d.q.trim());
    if(selected==='transactions'&&d.status)params.set('status',d.status.trim().toUpperCase());
    panel.textContent='Đang truy vấn SQL Server…';
    try{
      const rows=await request('/admin/finance/'+selected+'?'+params.toString());
      hasMore=rows.length===25;
      panel.innerHTML=table(rows,fields[selected]);
      view.querySelector('#hb-finance-page').textContent='Trang '+(currentPage+1);
      view.querySelector('#hb-finance-prev').disabled=currentPage===0;
      view.querySelector('#hb-finance-next').disabled=!hasMore;
    }catch(err){panel.innerHTML=`<div class="note error">${esc(err.message)}</div>`;}
  };
  view.querySelectorAll('[data-finance-tab]').forEach(b=>b.onclick=()=>{
    selected=b.dataset.financeTab;currentPage=0;
    view.querySelectorAll('[data-finance-tab]').forEach(x=>x.classList.toggle('active',x===b));
    view.querySelector('#hb-finance-title').textContent=sections.find(x=>x[0]===selected)[1];load();
  });
  filter.onsubmit=ev=>{ev.preventDefault();currentPage=0;load();};
  view.querySelector('#hb-finance-prev').onclick=()=>{if(currentPage>0){currentPage--;load();}};
  view.querySelector('#hb-finance-next').onclick=()=>{if(hasMore){currentPage++;load();}};
  await load();
}

async function admin(){
  const [stats,all]=await Promise.all([
    request('/admin/statistics/overview').catch(()=>({})),
    request('/auctions/admin/sessions?size=100')
  ]);
  if(disposed)return;
  const sessions=Array.isArray(all)?all:[];
  const statusCount=key=>sessions.filter(a=>a.TrangThai===key).length;
  const actions=a=>{
    const state=String(a.TrangThai||'');
    const end=Date.parse(String(a.ThoiGianKetThucHienTai||'')+'Z');
    const server=Date.parse(String(a.ServerNow||'')+'Z');
    const due=Number.isFinite(server)&&Number.isFinite(end)&&server>=end;
    return `<a class="minor" href="#/auctions/${Number(a.MaPhien)}">Xem phiên</a>
      ${state==='ONGOING'&&!due?`<button class="minor" type="button" data-auc-action="pause" data-auc-id="${Number(a.MaPhien)}">Tạm dừng</button>`:''}
      ${state==='PAUSED'?`<button class="action" type="button" data-auc-action="resume" data-auc-id="${Number(a.MaPhien)}">Tiếp tục</button>`:''}
      ${['UPCOMING','ONGOING'].includes(state)&&!due?`<button class="minor hb-auc-danger" type="button" data-auc-action="cancel" data-auc-id="${Number(a.MaPhien)}">Hủy phiên</button>`:''}
      ${state==='ONGOING'&&due?`<button class="minor" type="button" data-auc-action="close" data-auc-id="${Number(a.MaPhien)}">Đồng bộ kết quả</button>`:''}
      <button class="minor" type="button" data-auc-history="${Number(a.MaPhien)}">Nhật ký</button>`;
  };
  const cards=[['ONGOING','Đang đấu giá'],['UPCOMING','Sắp diễn ra'],['PAUSED','Tạm dừng'],['ENDED','Đã kết thúc'],['CANCELED','Đã hủy']];
  view.innerHTML=header('Điều hành phiên đấu giá','Quản lý thời gian thực, thông báo vượt giá, gia hạn và kết quả theo SRS V2.0.')+
    `<div class="actionbar"><a href="#/admin" class="minor">← Kiểm duyệt tài sản</a><a href="#/auctions" class="minor">Xem sàn đấu giá</a><a href="#/admin/orders" class="minor">Đơn hàng & tranh chấp</a><a href="#/admin/finance" class="minor">Quản lý ví & giao dịch</a><button id="auc-admin-refresh" type="button" class="minor">Làm mới trạng thái</button></div>
    <div class="hb-auc-stat-grid">${cards.map(([code,label])=>`<article class="hb-auc-stat"><span>${esc(label)}</span><strong>${statusCount(code)}</strong></article>`).join('')}</div>
    <section class="panel"><div class="hb-auc-head"><div><h3>Danh sách phiên đấu giá</h3><p class="muted">Hiển thị cả phiên đã kết thúc/hủy. Các thao tác được mở theo trạng thái; hệ thống tự mở và chốt phiên theo lịch.</p></div><div class="hb-auc-filters"><input id="auc-admin-search" type="search" aria-label="Tìm phiên" placeholder="Mã phiên hoặc tên tài sản"><select id="auc-admin-status" aria-label="Lọc trạng thái"><option value="">Tất cả trạng thái</option>${cards.map(([code,label])=>`<option value="${code}">${esc(label)}</option>`).join('')}</select></div></div>
    <div class="scroll"><table class="table hb-auc-table"><thead><tr><th>Phiên / tài sản</th><th>Trạng thái</th><th>Giá cao nhất / lượt</th><th>Thời gian kết thúc</th><th>Điều hành</th></tr></thead><tbody id="auc-admin-rows"></tbody></table></div><p class="muted hb-auc-list-note">Hiển thị tối đa 100 phiên mới nhất. Gia hạn 30 giây và xác định người thắng được hệ thống thực hiện tự động; ADMIN không chọn người thắng thủ công.</p></section>
    <section class="panel" id="auc-admin-action-panel" hidden><h3 id="auc-action-title">Xử lý phiên</h3><form id="auc-admin-action-form" class="stack"><input type="hidden" name="sessionId"><input type="hidden" name="action"><p id="auc-action-context" class="muted"></p><div class="field" id="auc-action-reason-wrap"><label for="auc-action-reason">Lý do quản trị (bắt buộc)</label><textarea name="lyDo" id="auc-action-reason" maxlength="500" placeholder="Ghi rõ lý do để lưu nhật ký và phục vụ truy vết"></textarea></div><div class="actionbar"><button class="action" type="submit" id="auc-action-confirm">Xác nhận</button><button class="minor" type="button" id="auc-action-back">Đóng</button></div></form></section>
    <section class="panel" id="auc-audit-panel" hidden><div class="hb-auc-head"><h3 id="auc-audit-title">Nhật ký phiên</h3><button class="minor" type="button" id="auc-audit-close">Đóng nhật ký</button></div><div id="auc-audit-content">Đang tải...</div></section>
    <section class="panel"><h3>Tạo phiên từ yêu cầu đã duyệt</h3><p class="muted">Chọn sản phẩm đã được phê duyệt và chưa có phiên. Nhập theo giờ địa phương, hệ thống lưu UTC.</p><form id="new-session" class="formgrid"><div class="field"><label for="approved-request">Sản phẩm đã duyệt</label><select id="approved-request" name="maYeuCau" required disabled><option value="">Đang tải danh sách...</option></select><small id="approved-request-hint" class="muted"></small></div>${input('thoiGianBatDau','Bắt đầu (giờ máy tính)','datetime-local')}${input('thoiGianKetThuc','Kết thúc (giờ máy tính)','datetime-local')}<button class="action" type="submit" disabled>Tạo phiên</button></form></section>
    <section class="panel"><h3>Đơn hàng và tranh chấp</h3>
      <p class="muted">Theo dõi đơn hàng, thông tin người mua/người bán và danh sách yêu cầu tranh chấp cần xử lý.</p>
      <a class="action" href="#/admin/orders">Mở quản lý đơn hàng</a></section>`;
  const tableBody=view.querySelector('#auc-admin-rows');
  const paintTable=()=>{
    const term=view.querySelector('#auc-admin-search').value.trim().toLocaleLowerCase('vi');
    const state=view.querySelector('#auc-admin-status').value;
    const filtered=sessions.filter(a=>(!state||a.TrangThai===state)&&(!term||String(a.MaPhien).includes(term)||String(a.TenTaiSan||'').toLocaleLowerCase('vi').includes(term)));
    tableBody.innerHTML=filtered.length?filtered.map(a=>`<tr><td><strong>#${Number(a.MaPhien)} · ${esc(a.TenTaiSan)}</strong><div class="muted">Yêu cầu #${Number(a.MaYeuCau)} · Tài sản #${Number(a.MaTaiSan)}</div></td><td><span class="pill">${esc(displayValue(a.TrangThai))}</span>${a.TrangThai==='PAUSED'&&a.ThoiGianConLaiMs!=null?`<small class="hb-auc-sub">Còn ${Math.ceil(Number(a.ThoiGianConLaiMs)/1000)} giây</small>`:''}${Number(a.SoLanGiaHan)>0?`<small class="hb-auc-sub">${Number(a.SoLanGiaHan)} lần gia hạn</small>`:''}</td><td><strong>${money(a.GiaHienTai)}</strong><small class="hb-auc-sub">${Number(a.SoLuotGia||0)} lượt hợp lệ</small></td><td>${esc(stamp(a.ThoiGianKetThucHienTai))}${a.TrangThai==='CANCELED'&&a.LyDoHuy?`<small class="hb-auc-sub">Lý do: ${esc(a.LyDoHuy)}</small>`:''}${a.TrangThai==='ENDED'?`<small class="hb-auc-sub">${a.CoNguoiThang?`Người thắng #${Number(a.MaNguoiThang)}`:esc(displayValue(a.LyDoKetThuc))}</small>`:''}</td><td class="hb-auc-row-actions">${actions(a)}</td></tr>`).join(''):'<tr><td colspan="5"><div class="empty">Không có phiên phù hợp.</div></td></tr>';
  };
  paintTable();
  view.querySelector('#auc-admin-search').oninput=paintTable;
  view.querySelector('#auc-admin-status').onchange=paintTable;
  view.querySelector('#auc-admin-refresh').onclick=()=>admin();
  const actionPanel=view.querySelector('#auc-admin-action-panel');
  const actionForm=view.querySelector('#auc-admin-action-form');
  const actionNames={pause:'Tạm dừng phiên',resume:'Tiếp tục phiên',cancel:'Hủy phiên',close:'Đồng bộ kết quả hết hạn'};
  view.onclick=async event=>{
    const actionButton=event.target.closest('[data-auc-action]');
    if(actionButton){
      const id=Number(actionButton.dataset.aucId),action=actionButton.dataset.aucAction;
      if(!Number.isSafeInteger(id)||!actionNames[action])return;
      const item=sessions.find(a=>Number(a.MaPhien)===id);
      if(!item)return;
      actionForm.reset();actionForm.elements.sessionId.value=String(id);actionForm.elements.action.value=action;
      const requiresReason=['pause','cancel'].includes(action);
      view.querySelector('#auc-action-title').textContent=`${actionNames[action]} #${id}`;
      view.querySelector('#auc-action-context').textContent=`${item.TenTaiSan} · Hiện tại: ${displayValue(item.TrangThai)}. ${action==='cancel'?'Hủy không xác định người thắng và yêu cầu hoàn cọc.':'Mọi thay đổi được ghi nhật ký.'}`;
      view.querySelector('#auc-action-reason-wrap').hidden=!requiresReason;
      view.querySelector('#auc-action-reason').required=requiresReason;
      view.querySelector('#auc-action-confirm').textContent=actionNames[action];
      actionPanel.hidden=false;actionPanel.scrollIntoView({behavior:'smooth',block:'center'});
    }
    const logButton=event.target.closest('[data-auc-history]');
    if(logButton){
      const id=Number(logButton.dataset.aucHistory),panel=view.querySelector('#auc-audit-panel');
      panel.hidden=false;view.querySelector('#auc-audit-title').textContent=`Nhật ký phiên #${id}`;
      view.querySelector('#auc-audit-content').textContent='Đang tải nhật ký...';
      try{
        const entries=await request(`/auctions/admin/sessions/${id}/history`);
        if(disposed||!panel.isConnected)return;
        view.querySelector('#auc-audit-content').innerHTML=entries.length?`<div class="hb-auc-audit">${entries.map(r=>`<div><strong>${esc(({PAUSE:'Tạm dừng',RESUME:'Tiếp tục',CANCEL:'Hủy phiên',EXTEND:'Gia hạn 30 giây',FINISH:'Kết thúc phiên'})[r.HanhDong]||r.HanhDong)}</strong><span>${esc(stamp(r.TaoLuc))} · ${esc(displayValue(r.TrangThaiTruoc))} → ${esc(displayValue(r.TrangThaiSau))}</span>${r.LyDo?`<p>${esc(r.LyDo)}</p>`:''}<small>${r.MaNguoiThucHien?'ADMIN #'+Number(r.MaNguoiThucHien):'Hệ thống tự động'}</small></div>`).join('')}</div>`:'<div class="empty">Chưa có thao tác nào được ghi nhận kể từ bản nâng cấp này.</div>';
      }catch(error){view.querySelector('#auc-audit-content').textContent=error.message;}
      panel.scrollIntoView({behavior:'smooth',block:'center'});
    }
  };
  view.querySelector('#auc-action-back').onclick=()=>{actionPanel.hidden=true;};
  view.querySelector('#auc-audit-close').onclick=()=>{view.querySelector('#auc-audit-panel').hidden=true;};
  actionForm.onsubmit=async ev=>{
    ev.preventDefault();
    const form=formdata(actionForm),id=Number(form.sessionId),action=form.action;
    const reason=String(form.lyDo||'').trim();
    if(['pause','cancel'].includes(action)&&!reason){notice('Phải nhập lý do quản trị.',true);return;}
    if(!window.confirm(`Xác nhận ${actionNames[action].toLocaleLowerCase('vi')} #${id}?`))return;
    const button=view.querySelector('#auc-action-confirm');button.disabled=true;
    try{
      await request(`/auctions/${id}/${action}`,{method:'POST',body:['pause','cancel'].includes(action)?{lyDo:reason}:undefined});
      notice('Đã cập nhật phiên và lưu nhật ký.');await admin();
    }catch(error){notice(error.message,true);button.disabled=false;}
  };
  const picker=view.querySelector('#approved-request');
  const hint=view.querySelector('#approved-request-hint');
  const createButton=view.querySelector('#new-session button[type="submit"]');
  try{
    const items=await request('/auctions/admin/eligible-requests');if(disposed)return;
    picker.innerHTML=items.length?'<option value="">— Chọn sản phẩm đã duyệt —</option>'+items.map(r=>`<option value="${Number(r.MaYeuCau)}">${esc(r.TenTaiSan)} · ${esc(r.TenDanhMuc||'Chưa phân loại')} · ${categoryPrefixLabel(r.MaTienToGoc)} · Mã tài sản ${esc(r.MaTaiSanHienThi||r.MaTaiSan)}</option>`).join(''):'<option value="">Không có sản phẩm đủ điều kiện</option>';
    picker.disabled=!items.length;createButton.disabled=!items.length;
    hint.textContent=items.length?`Có ${items.length} sản phẩm đã duyệt, chưa có phiên.`:'Không có tài sản phù hợp tạo phiên.';
  }catch(error){hint.textContent='Không tải được sản phẩm: '+error.message;picker.disabled=true;createButton.disabled=true;}
  view.querySelector('#new-session').onsubmit=async ev=>{
    ev.preventDefault();const d=formdata(ev.target),requestId=Number(d.maYeuCau);
    if(!Number.isSafeInteger(requestId)||requestId<1){notice('Hãy chọn tài sản đã duyệt.',true);return;}
    const start=new Date(d.thoiGianBatDau),end=new Date(d.thoiGianKetThuc);
    if(!Number.isFinite(start.getTime())||!Number.isFinite(end.getTime())||start>=end){notice('Ngày giờ không hợp lệ.',true);return;}
    try{await request('/auctions',{method:'POST',body:{maYeuCau:requestId,thoiGianBatDau:start.toISOString().slice(0,19),thoiGianKetThuc:end.toISOString().slice(0,19)}});notice('Đã tạo phiên từ tài sản được duyệt.');await admin();}
    catch(error){notice(error.message,true);}
  };
}

  async function render(){
    if(disposed)return;
    streamAbort?.abort();streamAbort=null;clearTimeout(walletPollTimer);walletPollTimer=null;
    clearInterval(auctionClockTimer);auctionClockTimer=null;
    clearTimeout(auctionClockRefreshTimer);auctionClockRefreshTimer=null;
    clearTimeout(auctionLiveRefreshTimer);auctionLiveRefreshTimer=null;
    clearInterval(auctionLivePollTimer);auctionLivePollTimer=null;
    view.innerHTML='<div class="empty">Đang tải dữ liệu…</div>';
    const privatePages=['wallet','orders','order-detail','notifications','finance-admin','admin-orders','admin-statistics','admin-disputes','admin-dispute-detail'];
    if(privatePages.includes(page)&&!host.getToken()){
      view.innerHTML=header('Cần đăng nhập','Bạn có thể đăng nhập một lần cho toàn bộ website HueBid.')+
        '<div class="note">Vui lòng <a href="#/login" class="action-link">đăng nhập</a> để xem thông tin của bạn.</div>';
      return;
    }
    if(['admin','finance-admin','admin-orders','admin-statistics','admin-disputes','admin-dispute-detail'].includes(page)&&!host.getRoles().includes('ADMIN')){
      view.innerHTML=header('Truy cập quản trị','Khu vực này dành riêng cho quản trị viên.')+
        '<div class="note">Tài khoản hiện tại không có quyền quản trị đấu giá.</div>';
      return;
    }
    try{
      if(page==='auction-detail')return await auctionDetail(detailId);
      if(page==='order-detail')return await orderDetail(detailId);
      if(page==='auctions')return await auctions();
      if(page==='payment-demo')return paymentDemo();
      if(page==='wallet')return await wallet();
      if(page==='orders')return await orders();
      if(page==='notifications')return await notifications();
      if(page==='search')return await search();
      if(page==='admin')return await admin();
      if(page==='finance-admin')return await financeAdmin();
      if(page==='admin-orders')return await adminOrders();
      if(page==='admin-statistics')return await adminStatistics();
      if(page==='admin-disputes')return await adminDisputes();
      if(page==='admin-dispute-detail')return await adminDisputeDetail(detailId);
      view.innerHTML=header('HueBid','Không tìm thấy chức năng.');
    }catch(err){if(!disposed)view.innerHTML=`<div class="note error">${esc(err.message)}</div>`;}
  }
  return {
    async show(parts){
      const [root,id]=parts;
      page=root==='admin'?'admin':root;
      if(root==='wallet'&&id==='demo')page='payment-demo';
      if(root==='admin'&&id==='finance')page='finance-admin';
      if(root==='admin'&&id==='orders')page='admin-orders';
      if(root==='admin'&&id==='statistics')page='admin-statistics';
      if(root==='admin'&&id==='disputes')page='admin-disputes';
      if(root==='admin'&&id==='disputes'&&parts[2]&&/^\d+$/.test(parts[2])){detailId=Number(parts[2]);page='admin-dispute-detail';}
      if((root==='auctions'||root==='orders')&&id&&/^\d+$/.test(id)){
        detailId=Number(id);page=root==='auctions'?'auction-detail':'order-detail';
      }
      await render();
    },
    dispose(){disposed=true;streamAbort?.abort();streamAbort=null;clearTimeout(walletPollTimer);walletPollTimer=null;clearInterval(auctionClockTimer);auctionClockTimer=null;clearTimeout(auctionClockRefreshTimer);auctionClockRefreshTimer=null;clearTimeout(auctionLiveRefreshTimer);auctionLiveRefreshTimer=null;clearInterval(auctionLivePollTimer);auctionLivePollTimer=null;}
  };
}
