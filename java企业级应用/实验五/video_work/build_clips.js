// 渲染各段无声画面母版，输出 concat.txt
const fs = require('fs');
const path = require('path');
const { spawnSync } = require('child_process');

const vw = __dirname;
const FF = 'C:\\Users\\yanha\\AppData\\Local\\Microsoft\\WinGet\\Packages\\Gyan.FFmpeg_Microsoft.Winget.Source_8wekyb3d8bbwe\\ffmpeg-9.0-full_build\\bin\\ffmpeg.exe';

const tiles = [
  ['portal.png', 16.842],
  ['portal.png', 32.988],
  ['portal.png', 12.170],
  ['portal_filter.png', 21.067],
  ['reader.png', 40.901],
  ['analytics.png', 49.126],
  ['console.png', 37.517],
  ['dialog.png', 18.755],
  ['console.png', 19.755],
  ['console.png', 17.175],
  ['portal.png', 19.584],
];

const clipsDir = path.join(vw, 'clips_final');
fs.mkdirSync(clipsDir, { recursive: true });

const vf = "scale=1920:1080:force_original_aspect_ratio=decrease:flags=lanczos," +
  "pad=1920:1080:(ow-iw)/2:(oh-ih)/2:color=0x20272f,format=yuv420p";

let total = 0;
const concatLines = [];

tiles.forEach(([img, dur], i) => {
  const out = path.join(clipsDir, `t${i}.mp4`);
  const args = ['-y', '-loop', '1', '-i', path.join(vw, 'shots', img),
    '-t', dur.toFixed(3), '-r', '30', '-vf', vf,
    '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '18', '-pix_fmt', 'yuv420p', '-an', out];
  const r = spawnSync(FF, args, { encoding: 'utf8' });
  if (r.status !== 0) { console.error('FAIL', img, r.stderr); process.exit(1); }
  total += dur;
  concatLines.push(`file 'clips_final/t${i}.mp4'`);
  console.log(`t${i} ${img} ${dur.toFixed(3)}s`);
});

fs.writeFileSync(path.join(vw, 'concat.txt'), concatLines.join('\n') + '\n', 'utf8');
console.log('total dur:', total.toFixed(3), 'concat.txt written');
