// --- OSRS SoundEffect (Index 4) Synthesizer -> 22050 Hz 16-bit PCM WAV ---
class ByteReader {
  constructor(u8) {
    this.u8 = u8;
    this.pos = 0;
  }
  u1() { return this.u8[this.pos++]; }
  s1() { const v = this.u8[this.pos++]; return v > 127 ? v - 256 : v; }
  u2() { const v = (this.u8[this.pos] << 8) | this.u8[this.pos + 1]; this.pos += 2; return v; }
  s2() { const v = this.u2(); return v > 32767 ? v - 65536 : v; }
  smart() {
    const peek = this.u8[this.pos];
    return peek < 128 ? this.u1() - 64 : this.u2() - 49152;
  }
  usmart() {
    const peek = this.u8[this.pos];
    return peek < 128 ? this.u1() : this.u2() - 32768;
  }
}

class SoundEnvelope {
  constructor() {
    this.segments = 2;
    this.durations = [0, 65535];
    this.phases = [0, 65535];
    this.start = 0;
    this.end = 0;
    this.form = 0;
    this.ticks = 0;
    this.phaseIndex = 0;
    this.step = 0;
    this.amplitude = 0;
    this.max = 0;
  }
  decode(r) {
    this.form = r.u1();
    this.start = r.u2(); // readInt in some revs? wait: OSRS SoundEnvelope uses int32 for start/end
    // Rewind 2 and read u4 for start/end
    r.pos -= 2;
    this.start = (r.u2() << 16) | r.u2();
    this.end = (r.u2() << 16) | r.u2();
    this.decodeSegments(r);
  }
  decodeSegments(r) {
    this.segments = r.u1();
    this.durations = new Array(this.segments);
    this.phases = new Array(this.segments);
    for (let i = 0; i < this.segments; i++) {
      this.durations[i] = r.u2();
      this.phases[i] = r.u2();
    }
  }
  reset() {
    this.ticks = 0;
    this.phaseIndex = 0;
    this.step = 0;
    this.amplitude = 0;
    this.max = 0;
  }
  doStep(period) {
    if (this.max >= this.ticks) {
      this.amplitude = this.phases[this.phaseIndex++] << 15;
      if (this.phaseIndex >= this.segments) this.phaseIndex = this.segments - 1;
      this.ticks = Math.trunc((this.durations[this.phaseIndex] / 65536.0) * period);
      if (this.ticks > this.max) {
        this.step = Math.trunc(((this.phases[this.phaseIndex] << 15) - this.amplitude) / (this.ticks - this.max));
      }
    }
    this.amplitude += this.step;
    this.max++;
    return (this.amplitude - this.step) >> 15;
  }
}

const NOISE = new Int32Array(32768);
let seed = 0x5215; // deterministic LCG noise
for (let i = 0; i < 32768; i++) {
  seed = (Math.imul(seed, 1103515245) + 12345) | 0;
  NOISE[i] = (seed & 1) ? 1 : -1;
}
const SINE = new Int32Array(32768);
for (let i = 0; i < 32768; i++) {
  SINE[i] = Math.trunc(Math.sin((i * 2 * Math.PI) / 32768) * 16384);
}

function evaluateWave(table, phase, amplitude, form) {
  if (form === 1) return (phase & 0x7fff) < 16384 ? amplitude : -amplitude;
  if (form === 2) return (SINE[phase & 0x7fff] * amplitude) >> 14;
  if (form === 3) return ((((phase & 0x7fff) * amplitude) >> 14) - amplitude);
  if (form === 4) return table[Math.trunc(phase / 2607) & 0x7fff] * amplitude;
  return 0;
}

class SoundInstrument {
  constructor() {
    this.oscVolume = [0, 0, 0, 0, 0];
    this.oscPitch = [0, 0, 0, 0, 0];
    this.oscDelays = [0, 0, 0, 0, 0];
    this.delayTime = 0;
    this.delayDecay = 100;
    this.duration = 500;
    this.offset = 0;
  }
  decode(r) {
    this.pitch = new SoundEnvelope(); this.pitch.decode(r);
    this.volume = new SoundEnvelope(); this.volume.decode(r);
    if (r.u1() !== 0) {
      r.pos--;
      this.pitchMod = new SoundEnvelope(); this.pitchMod.decode(r);
      this.pitchModAmp = new SoundEnvelope(); this.pitchModAmp.decode(r);
    }
    if (r.u1() !== 0) {
      r.pos--;
      this.volMod = new SoundEnvelope(); this.volMod.decode(r);
      this.volModAmp = new SoundEnvelope(); this.volModAmp.decode(r);
    }
    if (r.u1() !== 0) {
      r.pos--;
      this.gatingRelease = new SoundEnvelope(); this.gatingRelease.decode(r);
      this.gatingAttack = new SoundEnvelope(); this.gatingAttack.decode(r);
    }
    for (let i = 0; i < 10; i++) {
      const vol = r.usmart();
      if (vol === 0) break;
      if (i < 5) {
        this.oscVolume[i] = vol;
        this.oscPitch[i] = r.smart();
        this.oscDelays[i] = r.usmart();
      } else {
        r.smart();
        r.usmart();
      }
    }
    this.delayTime = r.usmart();
    this.delayDecay = r.usmart();
    this.duration = r.u2();
    this.offset = r.u2();
    // Optional filter
    const pairs0 = r.u1();
    if (pairs0 !== 0) {
      // skip filter coefficients cleanly
      const p0 = pairs0 >> 4;
      const p1 = pairs0 & 0xf;
      if (p0 > 0 || p1 > 0) {
        r.pos += 4; // unity
        const dirMask = r.u1();
        for (let dir = 0; dir < 2; dir++) {
          const cnt = dir === 0 ? p0 : p1;
          for (let j = 0; j < cnt; j++) { r.u2(); r.u2(); }
        }
        if (dirMask !== 0) {
          for (let dir = 0; dir < 2; dir++) {
            const cnt = dir === 0 ? p0 : p1;
            for (let j = 0; j < cnt; j++) {
              if ((dirMask & (1 << (dir * 4 + j))) !== 0) { r.u2(); r.u2(); }
            }
          }
        }
      }
    }
  }
  synthesize(sampleCount, durationMs) {
    const out = new Int32Array(sampleCount);
    if (sampleCount < 10) return out;
    const f = durationMs / (sampleCount + 0.0);
    this.pitch.reset();
    this.volume.reset();
    let pitchModStep = 0, pitchModBaseStep = 0, pitchModPhase = 0;
    if (this.pitchMod) {
      this.pitchMod.reset();
      this.pitchModAmp.reset();
      pitchModStep = Math.trunc(((this.pitchMod.end - this.pitchMod.start) * 32.768) / f);
      pitchModBaseStep = Math.trunc((this.pitchMod.start * 32.768) / f);
    }
    let volModStep = 0, volModBaseStep = 0, volModPhase = 0;
    if (this.volMod) {
      this.volMod.reset();
      this.volModAmp.reset();
      volModStep = Math.trunc(((this.volMod.end - this.volMod.start) * 32.768) / f);
      volModBaseStep = Math.trunc((this.volMod.start * 32.768) / f);
    }
    const phases = [0, 0, 0, 0, 0];
    const delays = this.oscDelays.map((d) => Math.trunc((d / 100.0) * sampleCount));
    const volSteps = new Int32Array(5);
    const pitchSteps = new Int32Array(5);
    const baseSteps = new Int32Array(5);
    for (let i = 0; i < 5; i++) {
      if (this.oscVolume[i] !== 0) {
        volSteps[i] = this.oscVolume[i];
        pitchSteps[i] = Math.trunc(((this.pitch.end - this.pitch.start) * 32.768 * Math.pow(1.0057929410678534, this.oscPitch[i])) / f);
        baseSteps[i] = Math.trunc((this.pitch.start * 32.768 * Math.pow(1.0057929410678534, this.oscPitch[i])) / f);
      }
    }
    for (let s = 0; s < sampleCount; s++) {
      const pChange = this.pitch.doStep(sampleCount);
      const vChange = this.volume.doStep(sampleCount);
      if (this.pitchMod) {
        const mp = this.pitchMod.doStep(sampleCount);
        const ma = this.pitchModAmp.doStep(sampleCount);
        pChange; // keep
        const mod = evaluateWave(NOISE, pitchModPhase, ma >> 1, this.pitchMod.form);
        pitchModPhase += ((mp * pitchModStep) >> 16) + pitchModBaseStep;
        var pEff = pChange + mod;
      } else {
        var pEff = pChange;
      }
      let vEff = vChange;
      if (this.volMod) {
        const mv = this.volMod.doStep(sampleCount);
        const ma = this.volModAmp.doStep(sampleCount);
        vEff = (vEff * (evaluateWave(NOISE, volModPhase, ma >> 1, this.volMod.form) + 32768)) >> 15;
        volModPhase += ((mv * volModStep) >> 16) + volModBaseStep;
      }
      for (let i = 0; i < 5; i++) {
        if (volSteps[i] !== 0) {
          const idx = s + delays[i];
          if (idx < sampleCount) {
            out[idx] += evaluateWave(NOISE, phases[i], (vEff * volSteps[i]) >> 15, this.pitch.form);
            phases[i] += ((pEff * pitchSteps[i]) >> 16) + baseSteps[i];
          }
        }
      }
    }
    if (this.delayTime > 0 && this.delayDecay > 0) {
      const delaySamples = Math.trunc((this.delayTime * sampleCount) / durationMs);
      for (let s = delaySamples; s < sampleCount; s++) {
        out[s] += Math.trunc((out[s - delaySamples] * this.delayDecay) / 100);
      }
    }
    return out;
  }
}

export function decodeSoundEffectToWav(bytes) {
  const r = new ByteReader(bytes);
  const instruments = new Array(10);
  for (let i = 0; i < 10; i++) {
    if (r.u1() !== 0) {
      r.pos--;
      instruments[i] = new SoundInstrument();
      instruments[i].decode(r);
    }
  }
  const start = r.u2();
  const end = r.u2();
  let durationMs = 0;
  for (const inst of instruments) {
    if (inst && inst.duration + inst.offset > durationMs) {
      durationMs = inst.duration + inst.offset;
    }
  }
  if (durationMs === 0) return null;
  const totalSamples = Math.trunc((durationMs * 22050) / 1000);
  const mix = new Int32Array(totalSamples);
  for (const inst of instruments) {
    if (!inst) continue;
    const durSamples = Math.trunc((inst.duration * 22050) / 1000);
    const offSamples = Math.trunc((inst.offset * 22050) / 1000);
    const pcm = inst.synthesize(durSamples, inst.duration);
    for (let j = 0; j < durSamples && j + offSamples < totalSamples; j++) {
      mix[j + offSamples] += pcm[j];
    }
  }
  // Write 16-bit PCM mono WAV (22050 Hz)
  const dataLen = totalSamples * 2;
  const wav = Buffer.allocUnsafe(44 + dataLen);
  wav.write('RIFF', 0);
  wav.writeUInt32LE(36 + dataLen, 4);
  wav.write('WAVEfmt ', 8);
  wav.writeUInt32LE(16, 16);
  wav.writeUInt16LE(1, 20); // PCM
  wav.writeUInt16LE(1, 22); // Mono
  wav.writeUInt32LE(22050, 24);
  wav.writeUInt32LE(44100, 28);
  wav.writeUInt16LE(2, 32);
  wav.writeUInt16LE(16, 34);
  wav.write('data', 36);
  wav.writeUInt32LE(dataLen, 40);
  for (let i = 0; i < totalSamples; i++) {
    let v = mix[i];
    if (v > 32767) v = 32767;
    else if (v < -32768) v = -32768;
    wav.writeInt16LE(v, 44 + i * 2);
  }
  return wav;
}

