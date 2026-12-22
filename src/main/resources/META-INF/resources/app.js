const $ = id => document.getElementById(id);
const SIDE = 64, COUNT = 12, STEPS = 16, INK = [255, 176, 84];
const names = await (await fetch('/api/names')).json();
$('names').append(...names.map(n => new Option(n)));

// the pad: lines in dots from 0 to 64, as the network sees them
const pad = $('pad'), pen = pad.getContext('2d');
let lines = [], line = null, seed = 1, number = 0, socket, dirty = true;
const trace = (context, size) => {
  context.strokeStyle = '#f4f7fa'; context.lineWidth = 2.6 * size / SIDE; context.lineCap = context.lineJoin = 'round';
  for (const l of lines) { context.beginPath(); context.moveTo(l[0] * size / SIDE, l[1] * size / SIDE); context.lineTo(l[0] * size / SIDE, l[1] * size / SIDE); for (let i = 2; i < l.length; i += 2) context.lineTo(l[i] * size / SIDE, l[i + 1] * size / SIDE); context.stroke(); }
};
const paint = () => { pen.clearRect(0, 0, pad.width, pad.height); trace(pen, pad.width); };
const changed = () => { dirty = true; paint(); };
const at = e => { const r = pad.getBoundingClientRect(); return [(e.clientX - r.left) / r.width * SIDE, (e.clientY - r.top) / r.height * SIDE].map(v => Math.min(SIDE, Math.max(0, v))); };
pad.onpointerdown = e => { pad.setPointerCapture(e.pointerId); line = at(e); if (lines.length < 80) lines.push(line); changed(); };
pad.onpointermove = e => { if (!line) return; const [x, y] = at(e); if (Math.hypot(x - line.at(-2), y - line.at(-1)) < .6 || line.length > 800) return; line.push(x, y); changed(); };
pad.onpointerup = pad.onpointercancel = () => { line = null; };
$('undo').onclick = () => { lines.pop(); changed(); };
$('clear').onclick = () => { lines = []; changed(); };
$('again').onclick = () => { seed++; changed(); };

const wanted = () => { const n = $('name').value.trim(); return names.find(x => x.toLowerCase() === n.toLowerCase()) ?? ''; };
const choose = n => { $('name').value = n; pick(); };
const pick = () => { document.querySelectorAll('#chips button').forEach(b => { b.ariaPressed = String(b.textContent.toLowerCase() === ($('name').value.trim().toLowerCase() || 'anything')); }); dirty = true; };
$('name').oninput = pick;
$('name').onfocus = () => $('name').select();
$('chips').append(...['cat', 'owl', 'face', 'flower', 'bicycle', 'sailboat', 'house', 'snowman', 'octopus', 'dragon', 'anything'].map(n => { const b = document.createElement('button'); b.textContent = n; b.onclick = () => choose(n === 'anything' ? '' : n); return b; }));
$('name').placeholder = 'anything';
pick();

// the endings: 64 x 64 dots each, enlarged, with edges made sharp again
const tiles = Array.from({length: COUNT}, () => { const c = document.createElement('canvas'); c.width = c.height = 224; $('endings').append(c); return c.getContext('2d', {willReadFrequently: true}); });
const small = new OffscreenCanvas(SIDE, SIDE), dots = small.getContext('2d'), image = dots.createImageData(SIDE, SIDE);
function show(bytes, step) {
  const sharp = Math.max(0, (step / STEPS - .5) * 2), low = 112 * sharp, high = 255 - 75 * sharp; // soft while it is noise
  tiles.forEach((tile, t) => {
    for (let i = 0; i < SIDE * SIDE; i++) { const v = bytes[5 + t * SIDE * SIDE + i]; image.data[4 * i] = image.data[4 * i + 1] = image.data[4 * i + 2] = v; image.data[4 * i + 3] = 255; }
    dots.putImageData(image, 0, 0);
    const size = tile.canvas.width; tile.imageSmoothingQuality = 'high'; tile.drawImage(small, 0, 0, size, size);
    const large = tile.getImageData(0, 0, size, size), d = large.data;
    for (let i = 0; i < d.length; i += 4) { let a = Math.min(1, Math.max(0, (d[i] - low) / (high - low))); a = a * a * (3 - 2 * a); d[i] = 5 + a * (INK[0] - 5); d[i + 1] = 7 + a * (INK[1] - 7); d[i + 2] = 10 + a * (INK[2] - 10); }
    tile.putImageData(large, 0, 0); trace(tile, size);
  });
}

let newest = null;
const frame = () => { if (newest) { show(newest, newest[4]); newest = null; } requestAnimationFrame(frame); };
requestAnimationFrame(frame);

function connect() {
  socket = new WebSocket(`${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/finish`);
  socket.binaryType = 'arraybuffer';
  socket.onopen = async () => {
    const {version, java, startMillis, pid} = await (await fetch('/api/server')).json();
    $('server').className = 'server up'; $('server-name').textContent = `Quarkus ${version} is running`;
    $('server-facts').textContent = `Java ${java}, started in ${(startMillis / 1000).toFixed(1)} s, process ${pid}`; dirty = true;
  };
  socket.onmessage = ({data}) => { const bytes = new Uint8Array(data); if (new DataView(data).getInt32(0, true) === number) newest = bytes; };
  socket.onclose = () => { $('server').className = 'server down'; $('server-name').textContent = 'Quarkus has stopped'; $('server-facts').textContent = 'waiting for it to come back'; $('server-last').textContent = ''; setTimeout(connect, 1500); };
}
connect();
let ready = false;
setInterval(() => {
  if (!dirty || !ready || socket.readyState !== WebSocket.OPEN) return;
  dirty = false; number++;
  socket.send([number, seed, wanted(), ...lines.map(l => l.map(v => v.toFixed(1)).join(' '))].join('|'));
}, 100);
setInterval(async () => {
  if (socket.readyState !== WebSocket.OPEN) return;
  try {
    const s = await (await fetch('/api/status')).json(); ready = s.ready;
    $('speed').textContent = s.problem ? `No GPU: ${s.problem}` : !s.ready ? 'Loading the network' : s.millis ? `${COUNT} endings in ${Math.round(s.millis)} ms` : '';
    $('server-last').textContent = `WebSocket /finish ${s.pictures.toLocaleString('en')} pictures`;
  } catch { /* the socket tells when the server is gone */ }
}, 500);

const escape = s => s.replace(/[&<>]/g, c => ({'&': '&amp;', '<': '&lt;', '>': '&gt;'})[c]);
const highlight = text => escape(text).replace(
  /(\/\*[\s\S]*?\*\/|\/\/.*)|("[^"\n]*")|(@\w+)|\b(static|final|void|float|int|long|for|while|if|else|return|new|var|private|char|boolean|class|extends)\b|\b(\d[\w.]*)/g,
  (all, comment, string, annotation, keyword) => `<span class="${comment ? 'c' : string || annotation ? 'a' : keyword ? 'k' : 'n'}">${all}</span>`);
let code;
const select = tab => { document.querySelectorAll('[data-tab]').forEach(b => { b.ariaSelected = String(b.dataset.tab === tab); }); $('code').innerHTML = highlight(code[tab]); $('code').scrollTop = 0; };
document.querySelectorAll('[data-tab]').forEach(b => { b.onclick = () => select(b.dataset.tab); });
$('show').onclick = async () => {
  const open = $('panel').hidden;
  if (open) { code = await (await fetch('/api/code')).json(); select('painting'); }
  $('panel').hidden = !open; $('show').ariaPressed = String(open); $('show').textContent = open ? 'Hide the code' : 'Show the code';
};
