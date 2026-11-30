/**
 * 全局灵动交互指令：
 * - v-tilt：卡片 3D 微倾（±3.5°）+ 随鼠标坐标移动的 Linear 风格柔光高光斑（Spotlight Sheen）
 * - v-ripple：按钮 / 卡片点击时在元素内部扩散触感水波涟漪
 */

function prefersReducedMotion() {
  return (
    typeof window !== 'undefined' &&
    window.matchMedia &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  );
}

export const vTilt = {
  mounted(el, binding) {
    if (prefersReducedMotion()) return;
    const opts = typeof binding.value === 'object' && binding.value ? binding.value : {};
    const maxAngle = opts.max ?? 3.6;
    const hoverScale = opts.scale ?? 1.012;

    el.classList.add('xq-tilt-card');
    let rafId = 0;

    const onMove = (e) => {
      if (e.pointerType === 'touch') return;
      const rect = el.getBoundingClientRect();
      if (!rect.width || !rect.height) return;
      const px = (e.clientX - rect.left) / rect.width;
      const py = (e.clientY - rect.top) / rect.height;
      const rx = (0.5 - py) * maxAngle * 2;
      const ry = (px - 0.5) * maxAngle * 2;

      if (rafId) window.cancelAnimationFrame(rafId);
      rafId = window.requestAnimationFrame(() => {
        el.style.setProperty('--xq-mx', `${(px * 100).toFixed(1)}%`);
        el.style.setProperty('--xq-my', `${(py * 100).toFixed(1)}%`);
        el.style.setProperty('--xq-glare', '1');
        el.style.transform = `perspective(920px) rotateX(${rx.toFixed(2)}deg) rotateY(${ry.toFixed(2)}deg) scale3d(${hoverScale}, ${hoverScale}, 1)`;
      });
    };

    const onLeave = () => {
      if (rafId) window.cancelAnimationFrame(rafId);
      el.style.setProperty('--xq-glare', '0');
      el.style.transform = '';
    };

    el.__xqTiltCleanup = () => {
      if (rafId) window.cancelAnimationFrame(rafId);
      el.removeEventListener('pointermove', onMove);
      el.removeEventListener('pointerleave', onLeave);
      el.removeEventListener('pointercancel', onLeave);
    };

    el.addEventListener('pointermove', onMove, { passive: true });
    el.addEventListener('pointerleave', onLeave, { passive: true });
    el.addEventListener('pointercancel', onLeave, { passive: true });
  },
  unmounted(el) {
    el.__xqTiltCleanup?.();
    delete el.__xqTiltCleanup;
  },
};

export const vRipple = {
  mounted(el, binding) {
    if (prefersReducedMotion()) return;
    el.classList.add('xq-ripple-host');
    const customColor = typeof binding.value === 'string' ? binding.value : '';

    const onDown = (e) => {
      if (e.button !== 0 || el.disabled || el.classList.contains('is-disabled')) return;
      const rect = el.getBoundingClientRect();
      const size = Math.max(rect.width, rect.height) * 1.45;
      const x = e.clientX - rect.left - size / 2;
      const y = e.clientY - rect.top - size / 2;

      const wave = document.createElement('span');
      wave.className = 'xq-ripple-wave';
      wave.style.width = `${size}px`;
      wave.style.height = `${size}px`;
      wave.style.left = `${x}px`;
      wave.style.top = `${y}px`;
      if (customColor) {
        wave.style.background = customColor;
      }

      el.appendChild(wave);
      const cleanup = () => wave.remove();
      wave.addEventListener('animationend', cleanup, { once: true });
      window.setTimeout(cleanup, 600);
    };

    el.__xqRippleCleanup = () => {
      el.removeEventListener('pointerdown', onDown);
    };
    el.addEventListener('pointerdown', onDown, { passive: true });
  },
  unmounted(el) {
    el.__xqRippleCleanup?.();
    delete el.__xqRippleCleanup;
  },
};
