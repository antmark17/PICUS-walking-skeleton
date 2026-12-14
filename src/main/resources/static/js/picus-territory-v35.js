/* V35.6.6 - isolated cartographic layers, visible municipal areas; existing server candidates only. */
(() => {
  'use strict';
  const towns = new Map([
    ['DEMO-CENTRE',['Vico Equense',40.662,14.426]],
    ['DEMO-NEIGHBOR',['Castellammare di Stabia',40.694,14.480]],
    ['DEMO-OUTSIDE',['Gragnano',40.690,14.521]],
    ['DEMO-D',['Pompei',40.749,14.501]],
    ['DEMO-E',['Scafati',40.750,14.527]],
    ['DEMO-F',['Angri',40.738,14.572]]
  ]);
  // Geographic limits of Campania for this local demo; not a matching rule.
  const mapBounds = [[39.85,13.25],[41.75,16.25]];
  const localBoundaryUrl = document.currentScript?.src
    ? new URL('../assets/picus-geo/campania-municipalities-2023.geojson',document.currentScript.src).href
    : '/assets/picus-geo/campania-municipalities-2023.geojson';
  const townNames = new Set([...towns.values()].map(t=>t[0].toLowerCase()));
  let boundaryData;
  function getBoundaries(){
    if(!boundaryData)boundaryData=fetch(localBoundaryUrl,{credentials:'same-origin'}).then(r=>{
      if(!r.ok)throw new Error('Boundary file unavailable');return r.json();
    }).then(data=>{
      if(data.type!=='FeatureCollection'||!Array.isArray(data.features))throw new Error('Invalid GeoJSON');
      const features=data.features.filter(f=>typeof f.properties?.name==='string'&&['Polygon','MultiPolygon'].includes(f.geometry?.type));
      if(new Set(features.filter(f=>townNames.has(f.properties.name.trim().toLowerCase())).map(f=>f.properties.name.trim().toLowerCase())).size!==townNames.size)throw new Error('Incomplete municipal boundaries');
      return {type:'FeatureCollection',features};
    }).catch(()=>null);
    return boundaryData;
  }
  const instances = new Map();
  const icons={plus:'<path d="M12 5v14M5 12h14"/>',minus:'<path d="M5 12h14"/>',center:'<circle cx="12" cy="12" r="6"/><circle cx="12" cy="12" r="1.5"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3"/>',layers:'<path d="M3 6l6-2 6 2 6-2v14l-6 2-6-2-6 2zM9 4v14M15 6v14"/>',full:'<path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5"/>',bank:'<path d="M3 9 12 3l9 6H3Zm2 2v8m5-8v8m4-8v8m5-8v8M3 21h18"/>',opt:'<path d="M3 11 12 4l9 7M5 10v10h14V10M10 20v-6h4v6"/>'};
  const svg=k=>'<svg viewBox="0 0 24 24" aria-hidden="true">'+icons[k]+'</svg>';
  const escapeHtml=s=>String(s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));

  const make = (tag, cls, text) => {const e=document.createElement(tag);if(cls)e.className=cls;if(text!==undefined)e.textContent=text;return e;};
  const button = (cls,text,handler) => {const b=make('button',cls,text);b.type='button';b.addEventListener('click',handler);return b;};
  const labels = key => key==='all'?'Tutti i risultati':key==='remote'?'Solo da remoto':key==='unknown'?'Comune non mappato':towns.get(key)?.[0]||'Comune non mappato';
  function init(root){
    if(instances.has(root))return;
    const matching=root.matches('.g3-matching-panel');
    const optCatalog=!matching && !!root.querySelector('[data-filter-row]') && root.querySelector('.dashboard-heading h2')?.textContent.trim()==='Offerte dichiarate dalle OPT';
    const selector=matching?'[data-candidate-row][data-map-code]':'[data-filter-row][data-map-code]';
    const rows=[...root.querySelectorAll(selector)];
    const anchor=root.querySelector(matching?'.g3-match-group':'#g3-offers-list');
    if(!anchor||!rows.length)return;
    // The existing controller subtitle is organization · measure · municipality · date.
    // Recognize only exact known municipality names; never guess a location.
    const requestTownName=matching?(root.closest('[data-modal-subtitle]')?.dataset.modalSubtitle||'').split(' · ')[2]?.trim().replace(/\s*\(demo\)$/i,'').toLowerCase():null;
    const requestKey=[...towns].find(([,t])=>t[0].toLowerCase()===requestTownName)?.[0]||null;
    const unit=matching?'candidati':'offerte';
    const count=n=>`${n} ${n===1?(matching?'candidato':'offerta'):unit}`;
    const panel=make('details','v356-territory');panel.open=!matching;
    const summary=make('summary','v356-summary');const total=make('span','v356-summary-count');
    summary.append(make('strong','',matching?'Mostra mappa dei candidati':'Mappa degli erogatori'),total);
    const intro=make('p','v356-caption','Posizioni indicative dei centri comunali, non sedi operative. Ordine dei candidati e disponibilità invariati.');
    const layout=make('div','v356-layout');const left=make('div','v356-map-side');
    const frame=make('div','v356-map-frame');
    const chart=make('div','v356-chart');chart.setAttribute('aria-label','Mappa dei centri comunali');
    const tools=make('div','v356-map-tools');tools.hidden=true;
    function control(key,label,fn){const b=button('v356-control','',fn);b.innerHTML=svg(key);b.title=label;b.setAttribute('aria-label',label);tools.append(b);return b;}
    const zin=control('plus','Zoom avanti',()=>map?.zoomIn());
    const zout=control('minus','Zoom indietro',()=>map?.zoomOut());
    control('center','Inquadra risultati',()=>{if(map){map.invalidateSize({pan:false});fitResults();}});
    const layerButton=control('layers','Mostra o nascondi etichette',()=>{if(!map||!reference)return;labelsOn=!labelsOn;if(labelsOn)reference.addTo(map);else map.removeLayer(reference);layerButton.setAttribute('aria-pressed',String(labelsOn));});layerButton.setAttribute('aria-pressed','true');
    const fullButton=control('full','Schermo intero',async()=>{try{if(document.fullscreenElement===frame)await document.exitFullscreen();else if(frame.requestFullscreen)await frame.requestFullscreen();else note.textContent='Schermo intero non supportato dal browser.';}catch(e){note.textContent='Schermo intero non disponibile.';}});
    const onFull=()=>{fullButton.setAttribute('aria-pressed',String(document.fullscreenElement===frame));syncSize(true);};
    document.addEventListener('fullscreenchange',onFull);
    frame.append(chart,tools);
    const note=make('p','v356-caption v356-map-note','Caricamento cartografia…');note.setAttribute('role','status');
    const boundaryNote=make('p','v356-caption v356-boundary-note','');boundaryNote.setAttribute('role','status');
    const legend=make('div','v356-legend');legend.hidden=true;
    const legendItems=requestKey?[['request','Richiesta'],['neighbor','Comuni con candidati'],['opt','OPT'],['professional','Professionista'],['cluster','Più risultati nel comune']]:[['area','Comune con offerte'],['outline','Confine comunale'],[optCatalog?'opt':'professional',optCatalog?'OPT':'Singola offerta'],['cluster','Più offerte nel comune']];
    for(const [kind,label] of legendItems){const item=make('span','v356-legend-item');item.append(make('i','v356-key v356-key-'+kind),make('span','',label));legend.append(item);}
    const right=make('div','v356-results');const picker=make('div','v356-town-list');picker.setAttribute('role','group');picker.setAttribute('aria-label','Filtra i risultati della mappa per comune');
    const result=make('div','v356-result-area');const resultHeading=make('h3','v356-result-heading');const resultList=make('ul','v356-result-list');
    result.append(resultHeading,resultList);right.append(make('h3','v356-side-title',matching?'Erogatori compatibili':'Offerte per comune'),picker,result);frame.append(legend);left.append(frame,note,boundaryNote);layout.append(left,right);panel.append(summary,intro,layout);if(matching){root.append(panel);}else anchor.before(panel);
    const searchLabel=root.querySelector(matching?'.g3-match-search':'.g3-offers-search');
    const searchHolder=make('div','v565-search');right.insertBefore(searchHolder,result);
    const searchOrigin=searchLabel?document.createComment('Original search position'):null;
    if(searchLabel&&!matching){searchLabel.before(searchOrigin);if(panel.open)searchHolder.append(searchLabel);}else searchHolder.hidden=true;
    function placeSearch(){if(!searchLabel||matching)return;if(panel.open)searchHolder.append(searchLabel);else searchOrigin.after(searchLabel);}
    const workflow=root.closest('#g3-workflow-content');
    const rejectForm=workflow?.querySelector('form.g3-final-decision input[name="operation"][value="reject"]')?.closest('form');
    const rejectDisclosure=rejectForm?.closest('details');
    if(matching&&rejectDisclosure){const foot=make('div','v565-foot');foot.append(make('span','','Nessuna soluzione?'),button('secondary-button','Rifiuta richiesta',()=>{rejectDisclosure.open=true;rejectDisclosure.scrollIntoView({block:'center'});rejectForm.querySelector('select')?.focus({preventScroll:true});}));right.append(foot);}

    let selected='all', selectedRow=null, map=null, layer=null, tiles=null, reference=null, labelsOn=true, boundaries=null, currentCounts=new Map(), resize=null, lastBounds='', loaded=false, failed=false;
    let lastSize='', fitFrame=0, pendingFit=false;
    function visiblePoints(){return [...towns].filter(([key])=>(currentCounts.get(key)||0)>0||key===requestKey).map(([,t])=>[t[1],t[2]]);}
    function fitResults(){
      if(!map||!chart.clientWidth||!chart.clientHeight||!panel.open)return;
      const points=visiblePoints();
      if(points.length===1)map.setView(points[0],12,{animate:false});
      else if(points.length>1){const px=Math.min(85,Math.floor(chart.clientWidth/5));map.fitBounds(points,{paddingTopLeft:[Math.min(px,55),55],paddingBottomRight:[Math.max(px,55),Math.min(115,Math.floor(chart.clientHeight/3))],maxZoom:13,animate:false});}
      else map.setView([40.71,14.50],11,{animate:false});
    }
    function syncSize(forceFit=false){
      pendingFit=pendingFit||forceFit;
      cancelAnimationFrame(fitFrame);
      fitFrame=requestAnimationFrame(()=>{
        if(!map||!panel.open||!chart.clientWidth||!chart.clientHeight)return;
        const size=chart.clientWidth+'x'+chart.clientHeight;
        map.invalidateSize({pan:false});
        if(pendingFit||size!==lastSize){pendingFit=false;lastSize=size;fitResults();}
      });
    }
    const townKeyByName=new Map([...towns].map(([key,t])=>[t[0].toLowerCase(),key]));
    function boundaryStyle(feature){
      const key=townKeyByName.get(String(feature.properties?.name||'').trim().toLowerCase());
      const active=(currentCounts.get(key)||0)>0, isRequest=!!requestKey&&key===requestKey, focused=active&&selected===key;
      const amber=isRequest||(!requestKey&&active);
      const other=!!requestKey&&active&&!isRequest;
      return {color:focused?'#9c793e':amber?'#b18c56':other?'#638579':'#b8c0b9',weight:focused?2:amber?1.4:other?1:.6,opacity:amber||focused?1:.72,fill:true,fillColor:amber?'#f2c48d':other?'#1f5d4c':'#f6f5f0',fillOpacity:amber?.65:other?.09:.015,lineJoin:'round'};
    }
    function updateBoundaries(){if(boundaries)boundaries.setStyle(boundaryStyle);}
    const keyOf=r=>r.dataset.mapRemote==='true'?'remote':towns.has(r.dataset.mapCode)?r.dataset.mapCode:'unknown';
    const visible=()=>rows.filter(r=>!r.hidden&&!r.closest('[hidden]')&&getComputedStyle(r).display!=='none');
    function select(key){selected=key;selectedRow=null;render();}
    function rowType(row){const text=row.querySelector('.g3-match-name + .g3-small')?.textContent.trim();return (matching&&text==='Organizzazione OPT')||optCatalog?'opt':matching?'professional':'offer';}
    function focusRow(row,fly=true,scroll=false){selectedRow=row;const key=keyOf(row);resultList.querySelectorAll('.v356-result-row').forEach(li=>li.classList.toggle('is-focused',li._sourceRow===row));if(scroll){const li=[...resultList.children].find(el=>el._sourceRow===row);if(li)resultList.scrollTop+=li.getBoundingClientRect().top-resultList.getBoundingClientRect().top-5;}
      if(map&&towns.has(key)&&fly){const [,lat,lon]=towns.get(key);map.setView([lat,lon],Math.max(map.getZoom(),13),{animate:false});}draw(currentCounts);}

    function setupMap(){
      if(map||!panel.open||!chart.getClientRects().length||chart.clientWidth<1)return;
      if(!window.L){chart.hidden=true;note.textContent='Cartografia non disponibile. Usa i comuni e l’elenco dei risultati.';return;}
      try{
        map=L.map(chart,{scrollWheelZoom:false,preferCanvas:true,zoomControl:false,attributionControl:true,minZoom:9,maxZoom:17,maxBounds:mapBounds,maxBoundsViscosity:1,worldCopyJump:false}).setView([40.71,14.50],11);
        // Isolate map panes from the application's global SVG/icon rules.
        const terrainPane=map.createPane('v566-terrain');terrainPane.style.zIndex='200';terrainPane.style.pointerEvents='none';
        const boundaryPane=map.createPane('v566-boundaries');boundaryPane.style.zIndex='410';boundaryPane.style.pointerEvents='none';
        const referencePane=map.createPane('v566-reference');referencePane.style.zIndex='430';referencePane.style.pointerEvents='none';
        const opts={minZoom:9,maxZoom:17,maxNativeZoom:16,noWrap:true,referrerPolicy:'strict-origin-when-cross-origin'};
        tiles=L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Base/MapServer/tile/{z}/{y}/{x}',{...opts,pane:'v566-terrain',opacity:.68,attribution:'Tiles © <a href="https://www.esri.com/">Esri</a> · HERE, Garmin, OpenStreetMap contributors, GIS user community'});
        reference=L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Reference/MapServer/tile/{z}/{y}/{x}',{...opts,pane:'v566-reference'});
        tiles.on('tileload',()=>{loaded=true;if(!failed)note.textContent='';});
        tiles.on('tileerror',()=>{failed=true;note.textContent='Cartografia Esri parzialmente o totalmente non disponibile. L’elenco resta utilizzabile.';});
        tiles.addTo(map);reference.addTo(map);layer=L.layerGroup().addTo(map);
        // Reference tiles above base tiles, with no raster filter.
        if(reference.setZIndex)reference.setZIndex(2);
        tools.hidden=false;legend.hidden=false;
        const zoomState=()=>{zin.disabled=map.getZoom()>=map.getMaxZoom();zout.disabled=map.getZoom()<=map.getMinZoom();};map.on('zoomend',zoomState);zoomState();
        const targetMap=map;
        boundaryNote.textContent='Caricamento confini comunali…';
        getBoundaries().then(data=>{
          if(map!==targetMap||!root.isConnected)return;
          if(!data){boundaryNote.textContent='Confini comunali non caricati: verifica Install-Confini.ps1. La colorazione non è disponibile.';return;}
          try{
            // Canvas is independent of the global SVG sizing and stroke rules in picus.css.
            const renderer=L.canvas({pane:'v566-boundaries',padding:.35});
            boundaries=L.geoJSON(data,{pane:'v566-boundaries',renderer,interactive:false,style:boundaryStyle}).addTo(targetMap);
            legend.hidden=false;
            targetMap.attributionControl.addAttribution('<a href="https://www.istat.it/">ISTAT</a> / <a href="https://github.com/guglielmo/geojson-italy/tree/2023.1">geojson-italy 2023.1</a> · <a href="https://creativecommons.org/licenses/by/4.0/">CC BY 4.0</a>');
            boundaryNote.textContent=requestKey?'Confini ISTAT 2023. In ocra il comune della richiesta; in verde-grigio gli altri comuni con candidati.':'Confini ISTAT 2023. In ocra i comuni con risultati nei filtri attuali.';
          }catch(e){boundaryNote.textContent='Impossibile visualizzare i confini. Usa la cartografia di base.';}
        });

      }catch(e){if(map)map.remove();map=null;chart.hidden=true;tools.hidden=true;legend.hidden=true;note.textContent='Impossibile inizializzare la mappa. Usa l’elenco.';}
    }
    function draw(counts){
      currentCounts=counts;updateBoundaries();
      if(!map||!layer)return;
      layer.clearLayers();const points=[];
      const active=visible();
      for(const [key,[name,lat,lon]] of towns){
        const n=counts.get(key)||0,isRequest=key===requestKey;if(!n&&!isRequest)continue;points.push([lat,lon]);
        const groupRows=active.filter(r=>keyOf(r)===key);
        if(isRequest){const icon=L.divIcon({className:'v565-request',html:'<svg viewBox="0 0 30 38" aria-hidden="true"><path d="M15 1C7.8 1 2 6.7 2 13.8 2 23 15 37 15 37s13-14 13-23.2C28 6.7 22.2 1 15 1z" fill="#1f5d4c" stroke="#fff" stroke-width="2"/><circle cx="15" cy="14" r="4" fill="#fff"/></svg><span>'+escapeHtml(name)+'</span>',iconSize:[32,48],iconAnchor:[16,n?62:36]});L.marker([lat,lon],{icon,title:'Richiesta · '+name,keyboard:true,zIndexOffset:200}).addTo(layer).bindTooltip('Comune della richiesta · '+name);}
        if(!n)continue;
        const kind=n>1?'cluster':rowType(groupRows[0]);
        const focus=groupRows.includes(selectedRow)||selected===key;
        const icon=L.divIcon({className:'v565-pin '+kind+(focus?' is-focused':''),html:n>1?'<span>'+n+'</span>':svg(kind==='opt'?'opt':'bank'),iconSize:[34,34],iconAnchor:[17,17]});
        const marker=L.marker([lat,lon],{icon,title:name+' · '+count(n),alt:name,keyboard:true}).addTo(layer);
        marker.bindTooltip(escapeHtml(name+' · '+count(n)),{direction:'top',offset:[0,-19],permanent:!isRequest,className:'v566-town-label',opacity:1});marker.on('click',()=>{select(key);if(groupRows.length===1)focusRow(groupRows[0],false,true);});
      }
      const signature=JSON.stringify(points);
      if(signature!==lastBounds){lastBounds=signature;syncSize(true);}
      if(!points.length)note.textContent='Nessun comune mappabile nei risultati correnti. Consulta l’elenco.';
      else if(loaded&&!failed)note.textContent='';
    }
    function go(row){
      if(matching&&!root.closest('.v3510-detail')){const choose=row.querySelector('[data-candidate-choose]');if(choose&&!choose.hidden&&!choose.disabled){if(choose.getAttribute('aria-pressed')!=='true')choose.click();const form=[...root.querySelectorAll('[data-candidate-panel]')].find(x=>x.dataset.candidatePanel===choose.dataset.candidateChoose&&!x.hidden);(form||row).scrollIntoView({block:'center',behavior:'auto'});const field=form?.querySelector('input[type=checkbox],button[type=submit]');(field||choose).focus({preventScroll:true});return;}}
      row.scrollIntoView({block:'center',behavior:'auto'});const target=row.querySelector('a[href],button:not([disabled]):not([hidden])');if(target&&target.getClientRects().length)target.focus({preventScroll:true});else{row.tabIndex=-1;row.focus({preventScroll:true});}
    }
    function render(){
      if(!root.isConnected)return;
      const active=visible(),counts=new Map();active.forEach(r=>{const key=keyOf(r);counts.set(key,(counts.get(key)||0)+1);});
      if(selected!=='all'&&!counts.get(selected))selected='all';
      total.textContent=`${count(active.length)} · ${active.filter(r=>towns.has(keyOf(r))).length} con comune mappato`;
      const focusedKey=picker.contains(document.activeElement)?document.activeElement.dataset.townKey:null;
      picker.replaceChildren();for(const key of ['all',...towns.keys(),'remote','unknown']){
        const n=key==='all'?active.length:counts.get(key)||0;if(key!=='all'&&!n)continue;
        const b=button('v356-town','',()=>select(key));b.dataset.townKey=key;b.setAttribute('aria-pressed',String(selected===key));b.append(make('span','',labels(key)),make('strong','',String(n)));picker.append(b);if(focusedKey===key)b.focus({preventScroll:true});
      }
      const filtered=active.filter(r=>selected==='all'||keyOf(r)===selected);if(!filtered.includes(selectedRow))selectedRow=filtered.find(r=>r.querySelector('.g3-recommended'))||filtered[0]||null;resultHeading.textContent=`${labels(selected)} · ${count(filtered.length)}`;resultList.replaceChildren();
      if(!filtered.length)resultList.append(make('li','v356-caption','Nessun risultato per i filtri correnti.'));
      for(const row of filtered){
        const title=(matching?row.querySelector('.g3-match-name'):row.querySelector('h3'))?.textContent?.trim()||'Risultato';
        const key=keyOf(row);const meta=matching?labels(key):[row.querySelector('.g3-provider-name p')?.textContent?.trim(),labels(key)].filter(Boolean).join(' · ');
        const recommended=matching&&!!row.querySelector('.g3-recommended');
        const li=make('li','v356-result-row'+(recommended?' is-recommended':'')+(row===selectedRow?' is-focused':''));li._sourceRow=row;
        const icon=make('span','v565-card-icon '+rowType(row));icon.innerHTML=svg(rowType(row)==='opt'?'opt':'bank');
        const copy=make('div','v356-result-copy');const nameButton=button('v565-card-title',title,()=>focusRow(row));copy.append(nameButton,make('span','',meta));li.addEventListener('click',e=>{if(!e.target.closest('button,a'))focusRow(row);});
        if(matching){
          const kind=row.querySelector('.g3-match-name + .g3-small')?.textContent.trim();
          const area=row.querySelector('.v359-candidate-area')?.textContent.trim()||row.cells?.[2]?.querySelector('.g3-small')?.textContent.trim();
          const mode=row.querySelector('.g3-availability-mode')?.textContent.trim();
          const slots=row.querySelector('[data-availability-summary]')?.dataset.availabilitySummary||row.querySelector('.g3-availability-details summary span')?.textContent.trim()||row.querySelector('.g3-availability-slot')?.textContent.trim();
          if(kind||area)copy.append(make('span','',[kind,area].filter(Boolean).join(' · ')));
          if(mode||slots)copy.append(make('span','v356-result-availability',[mode,slots].filter(Boolean).join(' · ')));
          if(recommended)copy.append(make('span','v356-recommended-label','Prima scelta'));
        }
        const choice=row.querySelector('[data-candidate-choose]');const canChoose=matching&&!root.closest('.v3510-detail')&&choice&&!choice.hidden&&!choice.disabled;
        li.append(icon,copy,button((canChoose?'primary-button':'secondary-button')+' v356-go',canChoose?'Scegli erogatore':matching?'Mostra candidato':'Mostra in elenco',()=>{focusRow(row,false);go(row);}));resultList.append(li);
      }
      setupMap();draw(counts);
    }
    const observer=new MutationObserver(render);root.querySelectorAll('[data-candidate-choose]').forEach(b=>observer.observe(b,{attributes:true,attributeFilter:['hidden','disabled']}));rows.forEach(r=>observer.observe(r,{attributes:true,attributeFilter:['hidden','style']}));root.querySelectorAll('.g3-match-group').forEach(g=>observer.observe(g,{attributes:true,attributeFilter:['hidden']}));
    panel.addEventListener('toggle',()=>{placeSearch();if(panel.open){render();syncSize(true);}});
    instances.set(root,()=>{cancelAnimationFrame(fitFrame);observer.disconnect();resize?.disconnect();document.removeEventListener('fullscreenchange',onFull);map?.remove();map=null;});render();
    if(window.ResizeObserver){resize=new ResizeObserver(()=>{if(chart.clientWidth&&chart.clientHeight&&panel.open){if(!map)render();else syncSize();}});resize.observe(chart);}
  }
  function scan(scope=document){
    for(const [root,dispose] of instances){if(!root.isConnected){dispose();instances.delete(root);}}
    const selector='.g3-matching-panel,.g3-provider-panel';
    if(scope.matches?.(selector))init(scope);
    scope.querySelectorAll?.(selector).forEach(init);
  }
  window.PicusTerritory={scan};
  function start(){scan();const watcher=new MutationObserver(records=>{let relevant=false;for(const r of records){for(const node of [...r.addedNodes,...r.removedNodes]){if(node.nodeType===1&&(node.matches?.('.g3-matching-panel,.g3-provider-panel')||node.querySelector?.('.g3-matching-panel,.g3-provider-panel'))){relevant=true;break;}}if(relevant)break;}if(relevant)scan();});watcher.observe(document.body,{childList:true,subtree:true});}
  if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',start,{once:true});else start();
})();
