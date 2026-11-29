/**
 * 零依赖 Web Audio API 疗愈白噪音引擎
 * 直接在浏览器内实时合成自然声场，离线可用、无外链失效风险：
 * - rain   : 细雨檐下（粉红噪声 + 高频雨滴微闪滤波）
 * - ocean  : 海浪轻拍（布朗噪声 + 6.5秒慢潮汐 LFO 调制）
 * - forest : 林间微风（双带通滤波器慢扫频）
 * - bowl   : 432Hz 颂钵泛音（温和三频谐波共振）
 */

class SanctuarySoundscape {
  constructor() {
    this.ctx = null;
    this.masterGain = null;
    this.channels = {};
    this.volumes = {
      rain: 0,
      ocean: 0,
      forest: 0,
      bowl: 0,
    };
    this.muted = false;
  }

  ensureContext() {
    if (typeof window === 'undefined') return null;
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return null;
    if (!this.ctx) {
      this.ctx = new AudioCtx();
      this.masterGain = this.ctx.createGain();
      this.masterGain.gain.value = 0.85;
      this.masterGain.connect(this.ctx.destination);
    }
    if (this.ctx.state === 'suspended') {
      this.ctx.resume().catch(() => {});
    }
    return this.ctx;
  }

  createNoiseBuffer(type = 'pink', seconds = 4) {
    const ctx = this.ensureContext();
    const length = ctx.sampleRate * seconds;
    const buffer = ctx.createBuffer(1, length, ctx.sampleRate);
    const data = buffer.getChannelData(0);

    if (type === 'brown') {
      let lastOut = 0;
      for (let i = 0; i < length; i++) {
        const white = Math.random() * 2 - 1;
        data[i] = (lastOut + 0.02 * white) / 1.02;
        lastOut = data[i];
        data[i] *= 3.2;
      }
      return buffer;
    }

    // Pink noise (Paul Kellet algorithm)
    let b0 = 0,
      b1 = 0,
      b2 = 0,
      b3 = 0,
      b4 = 0,
      b5 = 0,
      b6 = 0;
    for (let i = 0; i < length; i++) {
      const white = Math.random() * 2 - 1;
      b0 = 0.99886 * b0 + white * 0.0555179;
      b1 = 0.99332 * b1 + white * 0.0750759;
      b2 = 0.969 * b2 + white * 0.153852;
      b3 = 0.8665 * b3 + white * 0.3104856;
      b4 = 0.55 * b4 + white * 0.5329522;
      b5 = -0.7616 * b5 - white * 0.016898;
      data[i] = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.06;
      b6 = white * 0.115926;
    }
    return buffer;
  }

  startChannel(key) {
    if (this.channels[key]) return this.channels[key];
    const ctx = this.ensureContext();
    if (!ctx) return null;

    const gain = ctx.createGain();
    gain.gain.value = 0.0001;
    gain.connect(this.masterGain);

    const nodes = [];

    if (key === 'rain') {
      const src = ctx.createBufferSource();
      src.buffer = this.createNoiseBuffer('pink', 5);
      src.loop = true;

      const hp = ctx.createBiquadFilter();
      hp.type = 'highpass';
      hp.frequency.value = 420;

      const lp = ctx.createBiquadFilter();
      lp.type = 'lowpass';
      lp.frequency.value = 3400;

      src.connect(hp);
      hp.connect(lp);
      lp.connect(gain);
      src.start();
      nodes.push(src);
    } else if (key === 'ocean') {
      const src = ctx.createBufferSource();
      src.buffer = this.createNoiseBuffer('brown', 6);
      src.loop = true;

      const lp = ctx.createBiquadFilter();
      lp.type = 'lowpass';
      lp.frequency.value = 380;

      const waveGain = ctx.createGain();
      waveGain.gain.value = 0.55;

      const lfo = ctx.createOscillator();
      lfo.type = 'sine';
      lfo.frequency.value = 0.14; // ~7秒一次温柔海浪

      const lfoFilterDepth = ctx.createGain();
      lfoFilterDepth.gain.value = 240;
      lfo.connect(lfoFilterDepth);
      lfoFilterDepth.connect(lp.frequency);

      const lfoAmpDepth = ctx.createGain();
      lfoAmpDepth.gain.value = 0.35;
      lfo.connect(lfoAmpDepth);
      lfoAmpDepth.connect(waveGain.gain);

      src.connect(lp);
      lp.connect(waveGain);
      waveGain.connect(gain);
      src.start();
      lfo.start();
      nodes.push(src, lfo);
    } else if (key === 'forest') {
      const src = ctx.createBufferSource();
      src.buffer = this.createNoiseBuffer('pink', 5);
      src.loop = true;

      const bp = ctx.createBiquadFilter();
      bp.type = 'bandpass';
      bp.frequency.value = 620;
      bp.Q.value = 2.6;

      const lfo = ctx.createOscillator();
      lfo.type = 'sine';
      lfo.frequency.value = 0.09;
      const depth = ctx.createGain();
      depth.gain.value = 260;
      lfo.connect(depth);
      depth.connect(bp.frequency);

      src.connect(bp);
      bp.connect(gain);
      src.start();
      lfo.start();
      nodes.push(src, lfo);
    } else if (key === 'bowl') {
      const freqs = [216, 432, 648];
      const weights = [0.22, 0.14, 0.05];
      freqs.forEach((f, idx) => {
        const osc = ctx.createOscillator();
        osc.type = 'sine';
        osc.frequency.value = f;

        const subGain = ctx.createGain();
        subGain.gain.value = weights[idx];

        // 微妙慢拍频呼吸感
        const lfo = ctx.createOscillator();
        lfo.frequency.value = 0.18 + idx * 0.07;
        const lfoGain = ctx.createGain();
        lfoGain.gain.value = weights[idx] * 0.35;
        lfo.connect(lfoGain);
        lfoGain.connect(subGain.gain);

        osc.connect(subGain);
        subGain.connect(gain);
        osc.start();
        lfo.start();
        nodes.push(osc, lfo);
      });
    }

    this.channels[key] = { gain, nodes };
    return this.channels[key];
  }

  disposeChannel(key) {
    const ch = this.channels[key];
    if (!ch) return;
    delete this.channels[key];
    for (const node of ch.nodes || []) {
      try {
        node.stop?.();
      } catch {
        // 忽略已停止节点
      }
      try {
        node.disconnect?.();
      } catch {
        // 忽略已断开节点
      }
    }
    try {
      ch.gain?.disconnect?.();
    } catch {
      // 忽略
    }
  }

  setVolume(key, value) {
    const v = Math.max(0, Math.min(1, Number(value) || 0));
    this.volumes[key] = v;
    if (v > 0) {
      const ch = this.startChannel(key);
      if (ch && this.ctx) {
        const target = this.muted ? 0.0001 : Math.max(0.0001, v * 0.45);
        ch.gain.gain.cancelScheduledValues(this.ctx.currentTime);
        ch.gain.gain.setTargetAtTime(target, this.ctx.currentTime, 0.15);
      }
    } else if (this.channels[key] && this.ctx) {
      const ch = this.channels[key];
      ch.gain.gain.cancelScheduledValues(this.ctx.currentTime);
      ch.gain.gain.setTargetAtTime(0.0001, this.ctx.currentTime, 0.08);
      window.setTimeout(() => {
        if (this.volumes[key] <= 0.001) {
          this.disposeChannel(key);
          if (!this.isActive() && this.ctx?.state === 'running') {
            this.ctx.suspend().catch(() => {});
          }
        }
      }, 260);
    }
  }

  applyPreset(preset) {
    Object.keys(this.volumes).forEach((key) => {
      this.setVolume(key, preset[key] ?? 0);
    });
  }

  stopAll() {
    Object.keys(this.volumes).forEach((key) => {
      this.volumes[key] = 0;
      this.disposeChannel(key);
    });
    if (this.ctx?.state === 'running') {
      this.ctx.suspend().catch(() => {});
    }
  }

  isActive() {
    return !this.muted && Object.values(this.volumes).some((v) => v > 0.01);
  }

  /** 播放一声清澈治愈的颂钵/风铃短音 */
  playChime(frequency = 528, duration = 1.6) {
    const ctx = this.ensureContext();
    if (!ctx) return;
    const now = ctx.currentTime;

    const osc = ctx.createOscillator();
    const harmonic = ctx.createOscillator();
    const gain = ctx.createGain();

    osc.type = 'sine';
    osc.frequency.setValueAtTime(frequency, now);
    harmonic.type = 'triangle';
    harmonic.frequency.setValueAtTime(frequency * 2, now);

    const hGain = ctx.createGain();
    hGain.gain.value = 0.12;

    gain.gain.setValueAtTime(0.0001, now);
    gain.gain.exponentialRampToValueAtTime(0.14, now + 0.04);
    gain.gain.exponentialRampToValueAtTime(0.0001, now + duration);

    osc.connect(gain);
    harmonic.connect(hGain);
    hGain.connect(gain);
    gain.connect(this.masterGain || ctx.destination);

    osc.onended = () => {
      try {
        osc.disconnect();
        harmonic.disconnect();
        hGain.disconnect();
        gain.disconnect();
      } catch {
        // 忽略
      }
    };

    osc.start(now);
    harmonic.start(now);
    osc.stop(now + duration + 0.05);
    harmonic.stop(now + duration + 0.05);
  }
}

export const soundscape = new SanctuarySoundscape();
