(function () {
  'use strict';

  let cellW = 256;
  let cellH = 256;
  const FRAME_MS = 1000 / 30;
  const SPRITE_URL = './particles/particles_4x4.png';

  const backCanvas = document.getElementById('stage-particles-back');
  const frontCanvas = document.getElementById('stage-particles-front');
  if (!backCanvas || !frontCanvas) return;

  const backCtx = backCanvas.getContext('2d');
  const frontCtx = frontCanvas.getContext('2d');
  if (!backCtx || !frontCtx) return;

  const spriteImg = new Image();
  let sheetReady = false;
  spriteImg.onload = function () {
    const nw = spriteImg.naturalWidth / 4;
    const nh = spriteImg.naturalHeight / 4;
    if (nw >= 1 && nh >= 1) {
      cellW = nw;
      cellH = nh;
      sheetReady = true;
    }
  };
  spriteImg.src = SPRITE_URL;

  const VALID_EFFECTS = new Set([
    'none', 'sakura', 'leaves', 'autumn', 'rain',
    'snow', 'bubbles', 'fireflies', 'embers', 'sparkles', 'bokeh',
  ]);
  const DENSITY_MULT = { low: 0.55, medium: 1.0, high: 1.55 };

  const BASE_COUNTS = {
    sakura: 20,
    leaves: 14,
    autumn: 16,
    rain: 54,
    snow: 32,
    bubbles: 14,
    fireflies: 18,
    embers: 20,
    sparkles: 16,
    bokeh: 12,
  };

  let currentEffect = 'none';
  let currentDensity = 'medium';
  let width = window.innerWidth || 390;
  let height = window.innerHeight || 480;
  let dpr = 1;
  let particles = [];
  let isPaused = false;
  let rafId = 0;
  let lastFrameTs = 0;

  function rand(min, max) {
    return min + Math.random() * (max - min);
  }

  function resize() {
    width = Math.max(1, window.innerWidth || 390);
    height = Math.max(1, window.innerHeight || 480);
    dpr = Math.min(window.devicePixelRatio || 1, 2);

    [backCanvas, frontCanvas].forEach((cv) => {
      cv.width = Math.round(width * dpr);
      cv.height = Math.round(height * dpr);
      cv.style.width = width + 'px';
      cv.style.height = height + 'px';
    });

    backCtx.setTransform(dpr, 0, 0, dpr, 0, 0);
    frontCtx.setTransform(dpr, 0, 0, dpr, 0, 0);
  }

  function clearAll() {
    backCtx.clearRect(0, 0, width, height);
    frontCtx.clearRect(0, 0, width, height);
  }

  function createParticle(effect, initialSpread) {
    const p = {
      effect,
      front: false,
      x: rand(-24, width + 24),
      y: initialSpread ? rand(-40, height + 40) : -32,
      vx: 0,
      vy: 0,
      size: 24,
      alpha: 1,
      baseAlpha: 1,
      rot: rand(0, Math.PI * 2),
      vrot: 0,
      swayAmp: 0,
      swaySpeed: 0,
      phase: rand(0, Math.PI * 2),
      flipX: Math.random() < 0.5 ? -1 : 1,
      col: 0,
      row: 0,
      streak: false,
      streakLen: 0,
      life: rand(0, 1),
      lifeSpeed: 0.4,
    };

    switch (effect) {
      case 'sakura': {
        const isBlossom = Math.random() < 0.16;
        p.col = isBlossom ? 2 : (Math.random() < 0.5 ? 0 : 1);
        p.row = 0;
        p.front = Math.random() < 0.25;
        p.size = p.front ? rand(26, 38) : rand(16, 28);
        p.vy = rand(28, 56) * (p.front ? 1.15 : 0.9);
        p.vx = rand(-18, -6);
        p.vrot = rand(-1.2, 1.2);
        p.swayAmp = rand(18, 42);
        p.swaySpeed = rand(0.9, 1.8);
        p.baseAlpha = p.front ? rand(0.68, 0.85) : rand(0.75, 0.95);
        p.alpha = p.baseAlpha;
        break;
      }
      case 'leaves': {
        p.col = 3;
        p.row = 0;
        p.front = Math.random() < 0.22;
        p.size = p.front ? rand(28, 40) : rand(18, 30);
        p.vy = rand(24, 48);
        p.vx = rand(-22, -4);
        p.vrot = rand(-1.0, 1.0);
        p.swayAmp = rand(26, 52);
        p.swaySpeed = rand(0.8, 1.5);
        p.baseAlpha = p.front ? rand(0.62, 0.82) : rand(0.75, 0.95);
        p.alpha = p.baseAlpha;
        break;
      }
      case 'autumn': {
        p.col = 3;
        p.row = 3;
        p.front = Math.random() < 0.24;
        p.size = p.front ? rand(30, 44) : rand(20, 34);
        p.vy = rand(26, 54);
        p.vx = rand(-24, -6);
        p.vrot = rand(-1.1, 1.1);
        p.swayAmp = rand(24, 54);
        p.swaySpeed = rand(0.75, 1.45);
        p.baseAlpha = p.front ? rand(0.66, 0.86) : rand(0.78, 0.96);
        p.alpha = p.baseAlpha;
        break;
      }
      case 'rain': {
        const useDroplet = Math.random() < 0.14;
        p.streak = !useDroplet;
        p.front = Math.random() < 0.28;
        if (p.streak) {
          p.streakLen = p.front ? rand(22, 34) : rand(14, 24);
          p.vy = p.front ? rand(520, 720) : rand(380, 560);
          p.vx = -p.vy * 0.17;
          p.baseAlpha = p.front ? rand(0.24, 0.36) : rand(0.18, 0.34);
          p.size = p.front ? 1.4 : 1.0;
        } else {
          p.col = 2;
          p.row = 1;
          p.size = p.front ? rand(14, 22) : rand(10, 16);
          p.vy = rand(310, 460);
          p.vx = -p.vy * 0.17;
          p.rot = 0.16;
          p.baseAlpha = p.front ? rand(0.42, 0.6) : rand(0.35, 0.55);
        }
        p.alpha = p.baseAlpha;
        break;
      }
      case 'snow': {
        const isCrystal = Math.random() < 0.35;
        p.col = isCrystal ? 0 : 1;
        p.row = 1;
        p.front = Math.random() < 0.25;
        p.size = isCrystal
          ? (p.front ? rand(20, 30) : rand(12, 22))
          : (p.front ? rand(14, 22) : rand(8, 16));
        p.vy = rand(18, 42) * (p.front ? 1.15 : 0.9);
        p.vx = rand(-10, 6);
        p.vrot = isCrystal ? rand(-0.6, 0.6) : 0;
        p.swayAmp = rand(12, 30);
        p.swaySpeed = rand(0.7, 1.4);
        p.baseAlpha = p.front ? rand(0.65, 0.85) : rand(0.6, 0.9);
        p.alpha = p.baseAlpha;
        break;
      }
      case 'bubbles': {
        p.col = 3;
        p.row = 1;
        p.front = Math.random() < 0.22;
        p.y = initialSpread ? rand(-20, height + 40) : height + 36;
        p.size = p.front ? rand(28, 48) : rand(16, 36);
        p.vy = -rand(20, 44);
        p.vx = rand(-6, 6);
        p.swayAmp = rand(12, 28);
        p.swaySpeed = rand(0.7, 1.4);
        p.rot = 0;
        p.baseAlpha = p.front ? rand(0.45, 0.65) : rand(0.55, 0.82);
        p.alpha = p.baseAlpha;
        break;
      }
      case 'fireflies': {
        p.col = 0;
        p.row = 2;
        p.front = Math.random() < 0.25;
        p.y = rand(24, height - 24);
        p.size = p.front ? rand(18, 28) : rand(12, 22);
        p.vx = rand(-10, 10);
        p.vy = rand(-8, 8);
        p.swayAmp = rand(10, 24);
        p.swaySpeed = rand(0.5, 1.1);
        p.lifeSpeed = rand(0.5, 1.2);
        p.baseAlpha = rand(0.65, 0.95);
        p.alpha = p.baseAlpha * 0.5;
        break;
      }
      case 'embers': {
        p.col = 1;
        p.row = 2;
        p.front = Math.random() < 0.25;
        p.y = initialSpread ? rand(0, height + 30) : height + 24;
        p.size = p.front ? rand(16, 26) : rand(10, 18);
        p.vy = -rand(32, 68);
        p.vx = rand(-14, 14);
        p.swayAmp = rand(10, 26);
        p.swaySpeed = rand(1.0, 2.0);
        p.lifeSpeed = rand(0.7, 1.4);
        p.baseAlpha = rand(0.7, 0.95);
        p.alpha = p.baseAlpha;
        break;
      }
      case 'sparkles': {
        const isBlue = Math.random() < 0.5;
        p.col = isBlue ? 3 : 2;
        p.row = 2;
        p.front = Math.random() < 0.25;
        p.x = rand(16, width - 16);
        p.y = rand(16, height - 16);
        p.size = p.front ? rand(20, 34) : rand(14, 28);
        p.rot = 0;
        p.vrot = rand(-0.25, 0.25);
        p.lifeSpeed = rand(0.45, 0.95);
        p.baseAlpha = p.front ? rand(0.55, 0.78) : rand(0.7, 0.95);
        p.alpha = 0;
        break;
      }
      case 'bokeh': {
        const pick = Math.random();
        p.col = pick < 0.42 ? 0 : (pick < 0.8 ? 1 : 2);
        p.row = 3;
        p.front = false;
        p.y = rand(0, height);
        p.size = rand(44, 108);
        p.vx = rand(-7, 7);
        p.vy = rand(-10, -2);
        p.swayAmp = rand(6, 16);
        p.swaySpeed = rand(0.25, 0.55);
        p.lifeSpeed = rand(0.2, 0.45);
        p.baseAlpha = rand(0.24, 0.5);
        p.alpha = p.baseAlpha;
        break;
      }
    }
    return p;
  }

  function rebuildParticles() {
    if (currentEffect === 'none') {
      particles = [];
      clearAll();
      return;
    }
    const base = BASE_COUNTS[currentEffect] || 16;
    const mult = DENSITY_MULT[currentDensity] || 1.0;
    const total = Math.max(4, Math.round(base * mult));
    particles = [];
    for (let i = 0; i < total; i++) {
      particles.push(createParticle(currentEffect, true));
    }
  }

  function wrapOrRespawn(p) {
    const pad = 54;
    if (p.effect === 'bubbles' || p.effect === 'embers' || p.effect === 'bokeh') {
      if (p.y < -pad || p.x < -pad || p.x > width + pad) {
        const fresh = createParticle(p.effect, false);
        fresh.y = p.effect === 'bokeh' ? height + rand(20, 60) : fresh.y;
        Object.assign(p, fresh);
      }
    } else if (p.effect === 'fireflies') {
      if (p.x < -pad) p.x = width + pad * 0.5;
      if (p.x > width + pad) p.x = -pad * 0.5;
      if (p.y < -pad) p.y = height + pad * 0.5;
      if (p.y > height + pad) p.y = -pad * 0.5;
    } else if (p.effect === 'rain') {
      if (p.y > height + pad || p.x < -pad) {
        const fresh = createParticle('rain', false);
        fresh.x = rand(-20, width + 120);
        fresh.y = rand(-80, -16);
        Object.assign(p, fresh);
      }
    } else if (p.effect !== 'sparkles') {
      if (p.y > height + pad || p.x < -pad || (p.vx > 0 && p.x > width + pad)) {
        const fresh = createParticle(p.effect, false);
        Object.assign(p, fresh);
      }
    }
  }

  function drawParticle(ctx, p) {
    if (p.alpha <= 0.01) return;
    if (p.streak) {
      ctx.save();
      ctx.globalAlpha = p.alpha;
      ctx.strokeStyle = 'rgba(205, 226, 255, 0.9)';
      ctx.lineWidth = p.size;
      ctx.lineCap = 'round';
      ctx.beginPath();
      ctx.moveTo(p.x, p.y);
      ctx.lineTo(p.x - p.streakLen * 0.17, p.y + p.streakLen);
      ctx.stroke();
      ctx.restore();
      return;
    }
    if (!sheetReady) return;
    ctx.save();
    ctx.globalAlpha = p.alpha;
    ctx.translate(p.x, p.y);
    if (p.rot) ctx.rotate(p.rot);
    if (p.flipX < 0) ctx.scale(-1, 1);
    const drawSize = p.effect === 'sparkles'
      ? p.size * (0.45 + 0.65 * Math.sin(Math.min(1, p.life) * Math.PI))
      : p.size;
    const half = drawSize * 0.5;
    ctx.drawImage(spriteImg, p.col * cellW, p.row * cellH, cellW, cellH, -half, -half, drawSize, drawSize);
    ctx.restore();
  }

  function step(dt, ts) {
    clearAll();
    const t = ts * 0.001;
    for (let i = 0; i < particles.length; i++) {
      const p = particles[i];
      if (p.effect === 'sparkles') {
        p.life += dt * p.lifeSpeed;
        p.rot += p.vrot * dt;
        if (p.life >= 1) {
          Object.assign(p, createParticle('sparkles', true));
          p.life = 0;
        }
        p.alpha = p.baseAlpha * Math.sin(p.life * Math.PI);
      } else {
        const sway = p.swayAmp ? Math.sin(t * p.swaySpeed + p.phase) * p.swayAmp * 0.5 : 0;
        p.x += (p.vx + sway) * dt;
        p.y += p.vy * dt;
        p.rot += p.vrot * dt;
        if (p.effect === 'fireflies' || p.effect === 'embers' || p.effect === 'bokeh') {
          p.life += dt * p.lifeSpeed;
          const pulse = 0.5 + 0.5 * Math.sin(p.life * Math.PI * 2 + p.phase);
          p.alpha = p.effect === 'bokeh'
            ? p.baseAlpha * (0.72 + 0.28 * pulse)
            : p.baseAlpha * (0.28 + 0.72 * pulse);
        } else {
          p.alpha = p.baseAlpha;
        }
        wrapOrRespawn(p);
      }
      drawParticle(p.front ? frontCtx : backCtx, p);
    }
  }

  function stopLoop() {
    if (rafId) {
      cancelAnimationFrame(rafId);
      rafId = 0;
    }
  }

  function loop(ts) {
    if (isPaused || document.hidden || currentEffect === 'none') {
      rafId = 0;
      return;
    }
    rafId = requestAnimationFrame(loop);
    if (lastFrameTs && ts - lastFrameTs < FRAME_MS) return;
    const dt = lastFrameTs ? Math.min(0.05, (ts - lastFrameTs) * 0.001) : 0.033;
    lastFrameTs = ts;
    step(dt, ts);
  }

  function startLoop() {
    if (isPaused || document.hidden || currentEffect === 'none' || rafId) return;
    lastFrameTs = 0;
    rafId = requestAnimationFrame(loop);
  }

  resize();
  window.addEventListener('resize', resize);

  window.ParticleEngine = {
    setConfig: function (effect, density) {
      const cleanEffect = VALID_EFFECTS.has(String(effect || '').toLowerCase())
        ? String(effect).toLowerCase()
        : 'none';
      const cleanDensity = DENSITY_MULT[String(density || '').toLowerCase()]
        ? String(density).toLowerCase()
        : 'medium';
      const changed = cleanEffect !== currentEffect || cleanDensity !== currentDensity;
      currentEffect = cleanEffect;
      currentDensity = cleanDensity;
      if (changed) {
        rebuildParticles();
      }
      if (currentEffect === 'none') {
        stopLoop();
        clearAll();
      } else {
        startLoop();
      }
    },
    pause: function () {
      isPaused = true;
      stopLoop();
    },
    resume: function () {
      isPaused = false;
      if (currentEffect !== 'none') {
        resize();
        startLoop();
      }
    },
    resize: resize,
  };
})();
