// 根据 timeline.json 生成 ASS 字幕
const fs = require('fs');
const path = require('path');

const vw = __dirname;
const tl = JSON.parse(fs.readFileSync(path.join(vw, 'timeline.json'), 'utf8'));

function ass(t) {
  let cs = Math.round((t - Math.floor(t)) * 100);
  let s = Math.floor(t);
  if (cs === 100) { cs = 0; s += 1; }
  const h = Math.floor(s / 3600);
  const m = Math.floor(s / 60) % 60;
  const sec = s % 60;
  return `${h}:${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}.${String(cs).padStart(2, '0')}`;
}

const header = `[Script Info]
ScriptType: v4.00+
PlayResX: 1920
PlayResY: 1080
WrapStyle: 0
ScaledBorderAndShadow: yes
Alignment: 2

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Default,Microsoft YaHei,36,&H00FFFFFF,&H000000FF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,2.8,1.1,2,100,100,50,1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
`;

const lines = tl.segments.map((g) => {
  const text = g.display.replace(/\r?\n/g, ' ');
  return `Dialogue: 0,${ass(g.start)},${ass(g.end)},Default,,0,0,0,,${text}`;
}).join('\n');

fs.writeFileSync(path.join(vw, 'subs.ass'), header + lines + '\n', 'utf8');
console.log('ASS written, cues:', tl.segments.length);
