'use strict';
(() => {
  const $ = id => document.getElementById(id);
  let token = null, page = 0, pages = 0, selected = null, selectedOffline = null, evidencePage = 0, evidencePages = 0, offlinePage = 0, offlinePages = 0, candidatePage = 0, candidatePages = 0;
  const text = (id, value) => { $(id).textContent = value == null || value === '' ? '—' : String(value); };
  const date = value => value ? value.replace('T', ' ').slice(0, 16) : 'Not recorded';
  async function api(path, options = {}) {
    const response = await fetch(path, { ...options, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}), ...options.headers }, cache: 'no-store' });
    if (!response.ok) {
      let data = {}; try { data = await response.json(); } catch (_) {}
      throw new Error(data.error || data.message || `Request failed (${response.status})`);
    }
    if (response.status === 204) return null;
    return (response.headers.get('content-type') || '').includes('application/json') ? response.json() : response.text();
  }
  function showLoggedOut(message = '') {
    token = null; selected = null; selectedOffline = null; $('workspace').hidden = true; $('login-panel').hidden = false; $('signout').hidden = true;
    $('login').reset(); text('login-error', message); if (!message) $('login-error').textContent = '';
  }
  $('login').addEventListener('submit', async event => {
    event.preventDefault(); $('login-error').textContent = '';
    const form = new FormData(event.currentTarget);
    try {
      const session = await api('/api/auth/login', {method:'POST', body:JSON.stringify({emailOrUsername:form.get('email'), password:form.get('password')})});
      if (!session.authorities || !session.authorities.includes('ROLE_ADMIN')) throw new Error('An administrator account is required.');
      token = session.accessToken; event.currentTarget.reset(); $('login-panel').hidden = true; $('workspace').hidden = false; $('signout').hidden = false;
      page = 0; offlinePage = 0; await Promise.all([loadQueue(), loadOffline()]);
    } catch (error) { showLoggedOut(error.message); }
  });
  $('signout').addEventListener('click', async () => { try { await api('/api/auth/logout', {method:'POST'}); } catch (_) {} showLoggedOut(); });
  $('refresh').addEventListener('click', () => { loadQueue(); loadOffline(); });
  $('prev').addEventListener('click', () => { if (page > 0) { page--; loadQueue(); } });
  $('next').addEventListener('click', () => { if (page + 1 < pages) { page++; loadQueue(); } });
  $('e-prev').addEventListener('click', () => { if (evidencePage > 0) { evidencePage--; loadEvidence(); } });
  $('e-next').addEventListener('click', () => { if (evidencePage + 1 < evidencePages) { evidencePage++; loadEvidence(); } });
  $('offline-prev').addEventListener('click', () => { if (offlinePage > 0) { offlinePage--; loadOffline(); } });
  $('offline-next').addEventListener('click', () => { if (offlinePage + 1 < offlinePages) { offlinePage++; loadOffline(); } });
  async function loadOffline() {
    try {
      const data=await api(`/api/admin/offline-gps?page=${offlinePage}&size=10`); offlinePages=data.totalPages||0;
      text('offline-page',offlinePages ? `${offlinePage+1} / ${offlinePages}` : ''); $('offline-prev').disabled=offlinePage===0; $('offline-next').disabled=offlinePage+1>=offlinePages;
      $('offline-list').replaceChildren();
      if (!data.content.length) { const empty=document.createElement('p'); empty.className='empty'; empty.textContent='No offline points need review.'; $('offline-list').append(empty); }
      for (const item of data.content) { const button=document.createElement('button'); button.className='queue-item'; const name=document.createElement('strong'); name.textContent=item.vehicleId; const meta=document.createElement('small'); meta.textContent=`Sequence ${item.sequenceNumber} · ${date(item.createdAt)}`; button.append(name,meta); button.addEventListener('click',()=>selectOffline(item.id)); $('offline-list').append(button); }
    } catch(error) { $('offline-list').replaceChildren(); const message=document.createElement('p'); message.className='empty'; message.textContent=error.message; $('offline-list').append(message); }
  }
  async function selectOffline(id) {
    try {
      const data=await api(`/api/admin/offline-gps/${encodeURIComponent(id)}`); selected=null; selectedOffline=id; $('offline-validation').textContent=''; $('empty-detail').hidden=true; $('detail-content').hidden=true; $('offline-detail').hidden=false; $('notice').textContent='';
      text('offline-vehicle',data.point.vehicleId); text('offline-id',data.id); text('offline-reason',data.reason||'Held for review'); text('offline-time',date(data.point.timestamp)); text('offline-sequence',data.point.sequenceNumber); text('offline-latitude',data.point.latitude); text('offline-longitude',data.point.longitude); loadQueue();
    } catch(error) { $('notice').textContent=error.message; }
  }
  $('validate-offline').addEventListener('click', async () => {
    if (!selectedOffline) return;
    const id=selectedOffline;
    try {
      await api(`/api/admin/offline-gps/${encodeURIComponent(id)}/historical-validation`);
      if (selectedOffline===id) text('offline-validation','Checks passed. This point remains held and is not approved for billing.');
    } catch (error) { if (selectedOffline===id) text('offline-validation',error.message); }
  });
  async function loadQueue() {
    $('queue-list').replaceChildren(); const loading = document.createElement('p'); loading.className='empty'; loading.textContent='Loading journeys…'; $('queue-list').append(loading);
    try {
      const data = await api(`/api/admin/route-reviews?page=${page}&size=20`); pages = data.totalPages || 0; text('count', data.totalElements || 0); text('page-label', pages ? `${page + 1} / ${pages}` : '');
      $('prev').disabled = page === 0; $('next').disabled = page + 1 >= pages; $('queue-list').replaceChildren();
      if (!data.content.length) { const empty=document.createElement('p'); empty.className='empty'; empty.textContent='No journeys waiting for review.'; $('queue-list').append(empty); }
      for (const route of data.content) {
        const button=document.createElement('button'); button.className='queue-item' + (selected?.segmentId === route.segmentId ? ' selected' : '');
        const row=document.createElement('div'); row.className='row'; const name=document.createElement('strong'); name.textContent=route.vehicleId; const tag=document.createElement('span'); tag.className='flag-tag'; tag.textContent='HELD'; row.append(name,tag);
        const meta=document.createElement('small'); meta.textContent=`${date(route.entryTime)}  ·  ${route.exitTime ? 'Exit recorded' : 'Incomplete'}`; button.append(row,meta); button.addEventListener('click', () => select(route)); $('queue-list').append(button);
      }
    } catch(error) { $('queue-list').replaceChildren(); const message=document.createElement('p'); message.className='empty'; message.textContent=error.message; $('queue-list').append(message); }
  }
  function select(route) {
    selected = route; selectedOffline=null; evidencePage = 0; $('empty-detail').hidden=true; $('offline-detail').hidden=true; $('detail-content').hidden=false; $('notice').textContent=''; $('decision-status').textContent=''; $('reason').value='';
    text('segment-short', route.segmentId.slice(0,8)); text('vehicle',route.vehicleId); text('segment-id',route.segmentId); text('entry',date(route.entryTime)); text('exit',date(route.exitTime));
    text('distance',route.distanceKm == null ? 'Not available' : `${route.distanceKm} km`); text('zone',route.tollZoneId); text('flags',route.fraudFlags || 'No flags recorded');
    $('repair-preview').hidden = !(route.fraudFlags || '').includes('UNTRUSTED_GPS_UPDATE'); $('repair-exit').value=''; $('repair-pairs').value=''; $('repair-result').textContent=''; $('repair-candidates').replaceChildren(); candidatePage=0; candidatePages=0; text('candidate-page',''); $('candidate-prev').disabled=true; $('candidate-next').disabled=true;
    $('approve').disabled=!route.exitTime || !route.distanceKm || (route.fraudFlags || '').includes('UNTRUSTED_GPS_UPDATE');
    loadQueue(); loadEvidence();
  }
  async function loadEvidence() {
    if (!selected) return; const id=selected.segmentId; $('evidence').replaceChildren(); text('evidence-count','Loading…');
    try {
      const data=await api(`/api/admin/route-reviews/${encodeURIComponent(id)}/evidence?page=${evidencePage}&size=20`); if (!selected || selected.segmentId!==id) return;
      const points=data.points; evidencePages=points.totalPages||0; text('evidence-count',`${points.totalElements} observations`); text('e-page',evidencePages ? `${evidencePage+1} / ${evidencePages}` : '');
      $('e-prev').disabled=evidencePage===0; $('e-next').disabled=evidencePage+1>=evidencePages;
      if (!points.content.length) { const empty=document.createElement('p'); empty.className='empty'; empty.textContent='No observations in this window.'; $('evidence').append(empty); }
      for (const point of points.content) {
        const row=document.createElement('div'); row.className='point'; const time=document.createElement('span'); time.className='time'; time.textContent=date(point.timestamp); const coords=document.createElement('span'); coords.className='mono'; coords.textContent=`${point.latitude}, ${point.longitude} · ${point.locationId}`; const state=document.createElement('span'); state.className=point.valid?'valid':'invalid'; state.textContent=point.valid?'Accepted':'Held'; row.append(time,coords,state); $('evidence').append(row);
      }
    } catch(error) { if (!selected || selected.segmentId!==id) return; evidencePages=0; $('e-prev').disabled=true; $('e-next').disabled=true; text('evidence-count','Unavailable'); text('e-page',''); const message=document.createElement('p'); message.className='empty'; message.textContent=error.message; $('evidence').append(message); }
  }
  async function decide(action) {
    if (!selected) return; const reason=$('reason').value.trim(); if (!reason) { text('decision-status','Enter a reason for your decision.'); return; }
    const message=action==='approve'?'Approve this journey and create a pending toll? No payment will be taken.':'Cancel this journey without creating a toll?'; if (!window.confirm(message)) return;
    $('approve').disabled=true; $('cancel-route').disabled=true; $('decision-status').textContent='';
    try { const result=await api(`/api/admin/route-reviews/${encodeURIComponent(selected.segmentId)}/${action}`, {method:'POST',body:JSON.stringify({reason})}); selected=null; $('detail-content').hidden=true; $('empty-detail').hidden=false; $('notice').textContent=result.decision==='APPROVED'?'Journey approved. A pending toll was created.':'Journey cancelled without a toll.'; await loadQueue(); }
    catch(error) { text('decision-status',error.message); $('approve').disabled=!selected.exitTime || !selected.distanceKm || (selected.fraudFlags||'').includes('UNTRUSTED_GPS_UPDATE'); }
    finally { $('cancel-route').disabled=false; }
  }
  $('approve').addEventListener('click',()=>decide('approve')); $('cancel-route').addEventListener('click',()=>decide('cancel'));
  $('load-candidates').addEventListener('click',()=>{candidatePage=0; loadCandidates();});
  $('candidate-prev').addEventListener('click',()=>{if(candidatePage>0){candidatePage--;loadCandidates();}});
  $('candidate-next').addEventListener('click',()=>{if(candidatePage+1<candidatePages){candidatePage++;loadCandidates();}});
  async function loadCandidates() {
    if (!selected) return; const id=selected.segmentId; $('repair-candidates').replaceChildren();
    try {
      const data=await api(`/api/admin/route-reviews/${encodeURIComponent(id)}/repair-candidates?page=${candidatePage}&size=20`); if (!selected || selected.segmentId!==id) return;
      candidatePages=data.totalPages||0; text('candidate-page',candidatePages ? `${candidatePage+1} / ${candidatePages}` : ''); $('candidate-prev').disabled=candidatePage===0; $('candidate-next').disabled=candidatePage+1>=candidatePages;
      if (!data.content.length) { const empty=document.createElement('p'); empty.className='empty'; empty.textContent='No observations available.'; $('repair-candidates').append(empty); }
      for (const point of data.content) { const row=document.createElement('div'); row.className='point'; const time=document.createElement('span'); time.className='time'; time.textContent=date(point.timestamp); const info=document.createElement('span'); info.className='mono'; info.textContent=`${point.locationId} · ${point.latitude}, ${point.longitude}`; const status=document.createElement('span'); status.className=point.valid?'valid':'invalid'; status.textContent=point.valid?'Accepted':'Held'; row.append(time,info,status); $('repair-candidates').append(row); }
    } catch(error) { if (selected && selected.segmentId===id) text('repair-result',error.message); }
  }
  $('preview-repair').addEventListener('click', async () => {
    if (!selected) return;
    const exitLocationId=$('repair-exit').value.trim(), replacements={};
    const uuid=/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
    if (!uuid.test(exitLocationId)) { text('repair-result','Enter a valid exit location ID.'); return; }
    for (const line of $('repair-pairs').value.split('\n').filter(line=>line.trim())) {
      const parts=line.split('=').map(part=>part.trim());
      if (parts.length!==2 || !uuid.test(parts[0]) || !uuid.test(parts[1]) || replacements[parts[0]]) { text('repair-result','Use one untrusted ID = replacement ID pair per line.'); return; }
      replacements[parts[0]]=parts[1];
    }
    try {
      const preview=await api(`/api/admin/route-reviews/${encodeURIComponent(selected.segmentId)}/repair-preview`, {method:'POST',body:JSON.stringify({exitLocationId,replacements})});
      text('repair-result',`Preview: ${preview.distanceKm} km from ${preview.acceptedPoints} accepted points. ${preview.hasPendingOfflinePoints ? 'Offline points still need review. ' : ''}No journey or toll was changed.`);
    } catch(error) { text('repair-result',error.message); }
  });
})();
