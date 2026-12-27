// 依据 timeline.json 渲染各段无声画面母版，输出 concat.txt
const fs = require('fs');
const path = require('path');
const { spawnSync } = require('child_process');

const vw = __dirname;
const FF = 'C:\\Users\\yanha\\AppData\\Local\\Microsoft\\WinGet\\Packages\\Gyan.FFmpeg_Microsoft.Winget.Source_8wekyb3d8bbwe\\ffmpeg-9.0-full_build\\bin\\ffmpeg.exe';

const tl = JSON.parse(fs.readFileSync(path.join(vw, 'timeline.json'), 'utf8'));
const segs = tl.segments;
const total = tl.total;

const clipsDir = path.join(vw, 'clips_final');
fs.mkdirSync(clipsDir, { recursive: true });

const vf = "scale=1920:1080:force_original_aspect_ratio=decrease:flags=lanczos," +
  "pad=1920:1080:(ow-iw)/2:(oh-ih)/2:color=0x20272f,format=yuv420p";

let totalDur = 0;
const concatLines = [];

segs.forEach((g, i) => {
  const next = segs[i + 1];
  const clipStart = i === 0 ? 0 : g.start;
  const span = next ? (next.start - clipStart) : (total - clipStart);
  const out = path.join(clipsDir, `t${i}.mp4`);
  const args = ['-y', '-loop', '1', '-i', path.join(vw, 'shots', g.shot),
    '-t', span.toFixed(3), '-r', '30', '-vf', vf,
    '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '18', '-pix_fmt', 'yuv420p', '-an', out];
  const r = spawnSync(FF, args, { encoding: 'utf8' });
  if (r.status !== 0) { console.error('FAIL', g.shot, r.stderr); process.exit(1); }
  totalDur += span;
  concatLines.push(`file 'clips_final/t${i}.mp4'`);
  console.log(`t${i} ${g.shot} ${span.toFixed(3)}s`);
});

fs.writeFileSync(path.join(vw, 'concat.txt'), concatLines.join('\n') + '\n', 'utf8');
console.log('total dur:', totalDur.toFixed(3), 'concat.txt written');
