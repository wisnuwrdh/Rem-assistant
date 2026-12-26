(function () {
  'use strict';

  const canvas = document.getElementById('live2d-canvas');
  const bridge = window.AndroidStageBridge || null;
  let modelReadySent = false;

  function reportError(msg) {
    if (!modelReadySent) {
      bridge?.onModelError?.(String(msg || 'unknown_error'));
    }
  }

  window.addEventListener('error', (e) => {
    reportError(e?.message || 'js_error');
  });
  window.addEventListener('unhandledrejection', (e) => {
    reportError(e?.reason?.message || e?.reason || 'unhandled_rejection');
  });

  const dpr = window.devicePixelRatio || 1;
  const app = new PIXI.Application({
    view: canvas,
    width: window.innerWidth || 390,
    height: window.innerHeight || 480,
    backgroundAlpha: 0,
    antialias: true,
    preserveDrawingBuffer: false,
    resolution: Math.min(dpr, 3),
    autoDensity: true,
    powerPreference: 'default',
    sharedTicker: false,
  });

  if (!app.renderer || !app.renderer.gl) {
    reportError('webgl_unavailable');
    return;
  }

  const ACTIVE_FPS = 60;
  const IDLE_FPS = 24;
  app.renderer.gl.pixelStorei(app.renderer.gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, false);
  app.ticker.minFPS = 12;
  app.ticker.maxFPS = ACTIVE_FPS;

  let model = null;
  let currentExpr = 'none';
  let currentAmbientMood = 'none';
  let blinkTimer = 0;
  let blinkState = 'open';
  let blinkT = 0;
  let idleBreath = 0;
  let idleHead = 0;
  let cursorX = 0.5;
  let cursorY = 0.5;
  let smoothCX = 0.5;
  let smoothCY = 0.5;

  let petActive = false;
  let petIntensity = 0;
  let petHairT = 0;
  let petBubbleShown = false;
  let wasPetting = false;
  let idleAngleZ = 0;
  let nudgeUntil = 0;

  let targetMouth = 0;
  let smoothMouth = 0;
  let isSpeaking = false;

  const P = {
    eyeL: 'PARAM_EYE_L_OPEN',
    eyeR: 'PARAM_EYE_R_OPEN',
    mouthY: 'PARAM_MOUTH_OPEN_Y',
    mouthF: 'PARAM_MOUTH_FORM',
    angleX: 'PARAM_ANGLE_X',
    angleY: 'PARAM_ANGLE_Y',
    angleZ: 'PARAM_ANGLE_Z',
    bodyX: 'PARAM_BODY_ANGLE_X',
    eyeX: 'PARAM_EYE_BALL_X',
    eyeY: 'PARAM_EYE_BALL_Y',
    breath: 'PARAM_BREATH',
    eyeLSmile: 'PARAM_EYE_L_SMILE',
    eyeRSmile: 'PARAM_EYE_R_SMILE',
    hairFL1: 'PARAM_HAIR_FRONT',
    hairSL1: 'PARAM_HAIR_SIDE',
  };

  const remFaceParams = {
    PARAM_MOUTH_FORM_01: { current: 0, target: 0, fadeIn: 0.06, fadeOut: 0.04 },
    PARAM_BROW_R_FORM: { current: 0, target: 0, fadeIn: 0.06, fadeOut: 0.04 },
    PARAM_BROW_L_FORM: { current: 0, target: 0, fadeIn: 0.06, fadeOut: 0.04 },
    PARAM_EYE_R_SMILE: { current: 0, target: 0, fadeIn: 0.05, fadeOut: 0.04 },
    PARAM_EYE_L_SMILE: { current: 0, target: 0, fadeIn: 0.05, fadeOut: 0.04 },
    PARAM_EYE_FORM: { current: 0, target: 0, fadeIn: 0.05, fadeOut: 0.04 },
    PARAM_CHEEK_01: { current: 0, target: 0, fadeIn: 0.04, fadeOut: 0.03 },
    PARAM_CHEEK_03: { current: 0, target: 0, fadeIn: 0.04, fadeOut: 0.03 },
    PARAM_TEAR_01: { current: 0, target: 0, fadeIn: 0.03, fadeOut: 0.02 },
  };

  const REM_FACE_MAP = {
    none: { PARAM_MOUTH_FORM_01: 0, PARAM_BROW_R_FORM: 0, PARAM_BROW_L_FORM: 0, PARAM_EYE_R_SMILE: 0, PARAM_EYE_L_SMILE: 0, PARAM_EYE_FORM: 0, PARAM_CHEEK_01: 0, PARAM_CHEEK_03: 0, PARAM_TEAR_01: 0 },
    happy: { PARAM_MOUTH_FORM_01: 1, PARAM_BROW_R_FORM: 0, PARAM_BROW_L_FORM: 0, PARAM_EYE_R_SMILE: 0, PARAM_EYE_L_SMILE: 0, PARAM_EYE_FORM: 0, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
    smile: { PARAM_MOUTH_FORM_01: 1, PARAM_BROW_R_FORM: 1, PARAM_BROW_L_FORM: 1, PARAM_EYE_R_SMILE: 0, PARAM_EYE_L_SMILE: 0, PARAM_EYE_FORM: 1, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
    appeal: { PARAM_MOUTH_FORM_01: 1, PARAM_BROW_R_FORM: 0.5, PARAM_BROW_L_FORM: 0.5, PARAM_EYE_R_SMILE: 1, PARAM_EYE_L_SMILE: 1, PARAM_EYE_FORM: 0, PARAM_CHEEK_01: 0.3, PARAM_TEAR_01: 0 },
    proud: { PARAM_MOUTH_FORM_01: 0.7, PARAM_BROW_R_FORM: 0.4, PARAM_BROW_L_FORM: 0.4, PARAM_EYE_R_SMILE: 0.35, PARAM_EYE_L_SMILE: 0.35, PARAM_EYE_FORM: 0, PARAM_CHEEK_01: 0.25, PARAM_TEAR_01: 0 },
    shame: { PARAM_MOUTH_FORM_01: -0.8, PARAM_BROW_R_FORM: -0.8, PARAM_BROW_L_FORM: -0.8, PARAM_EYE_R_SMILE: 0, PARAM_EYE_L_SMILE: 0, PARAM_EYE_FORM: 1, PARAM_CHEEK_01: 1, PARAM_CHEEK_03: 0.7, PARAM_TEAR_01: 0 },
    sad: { PARAM_MOUTH_FORM_01: -0.8, PARAM_BROW_R_FORM: -0.5, PARAM_BROW_L_FORM: -0.5, PARAM_EYE_R_SMILE: -1, PARAM_EYE_L_SMILE: -1, PARAM_EYE_FORM: 1, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
    cry: { PARAM_MOUTH_FORM_01: -0.8, PARAM_BROW_R_FORM: -0.5, PARAM_BROW_L_FORM: -0.5, PARAM_EYE_R_SMILE: -1, PARAM_EYE_L_SMILE: -1, PARAM_EYE_FORM: 1, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 1 },
    angry: { PARAM_MOUTH_FORM_01: -1, PARAM_BROW_R_FORM: -1, PARAM_BROW_L_FORM: -1, PARAM_EYE_R_SMILE: -0.7, PARAM_EYE_L_SMILE: -0.7, PARAM_EYE_FORM: -0.6, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
    upset: { PARAM_MOUTH_FORM_01: -2, PARAM_BROW_R_FORM: -0.8, PARAM_BROW_L_FORM: -0.8, PARAM_EYE_R_SMILE: -0.5, PARAM_EYE_L_SMILE: -0.5, PARAM_EYE_FORM: 1, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
    serious: { PARAM_MOUTH_FORM_01: -0.6, PARAM_BROW_R_FORM: -0.5, PARAM_BROW_L_FORM: -0.5, PARAM_EYE_R_SMILE: 0, PARAM_EYE_L_SMILE: 0, PARAM_EYE_FORM: -1, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
    surprise: { PARAM_MOUTH_FORM_01: -0.6, PARAM_BROW_R_FORM: -0.7, PARAM_BROW_L_FORM: -0.7, PARAM_EYE_R_SMILE: 0, PARAM_EYE_L_SMILE: 0, PARAM_EYE_FORM: 0, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
    doubt: { PARAM_MOUTH_FORM_01: -0.65, PARAM_BROW_R_FORM: -0.75, PARAM_BROW_L_FORM: -0.15, PARAM_EYE_R_SMILE: -0.15, PARAM_EYE_L_SMILE: -0.15, PARAM_EYE_FORM: -0.45, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
    puzzle: { PARAM_MOUTH_FORM_01: -0.35, PARAM_BROW_R_FORM: 0.45, PARAM_BROW_L_FORM: -0.55, PARAM_EYE_R_SMILE: 0, PARAM_EYE_L_SMILE: 0, PARAM_EYE_FORM: 0.35, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
    navi: { PARAM_MOUTH_FORM_01: 0.85, PARAM_BROW_R_FORM: 0.65, PARAM_BROW_L_FORM: 0.65, PARAM_EYE_R_SMILE: 0.45, PARAM_EYE_L_SMILE: 0.45, PARAM_EYE_FORM: 0.15, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
    wave: { PARAM_MOUTH_FORM_01: 1, PARAM_BROW_R_FORM: 0.6, PARAM_BROW_L_FORM: 0.6, PARAM_EYE_R_SMILE: 0.65, PARAM_EYE_L_SMILE: 0.65, PARAM_EYE_FORM: 0.1, PARAM_CHEEK_01: 0.35, PARAM_TEAR_01: 0 },
    nod: { PARAM_MOUTH_FORM_01: 0.55, PARAM_BROW_R_FORM: 0.25, PARAM_BROW_L_FORM: 0.25, PARAM_EYE_R_SMILE: 0.25, PARAM_EYE_L_SMILE: 0.25, PARAM_EYE_FORM: 0, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
    nervous: { PARAM_MOUTH_FORM_01: -0.7, PARAM_BROW_R_FORM: -0.7, PARAM_BROW_L_FORM: -0.7, PARAM_EYE_R_SMILE: 0, PARAM_EYE_L_SMILE: 0, PARAM_EYE_FORM: 1, PARAM_CHEEK_01: 0.8, PARAM_CHEEK_03: 0.5, PARAM_TEAR_01: 0 },
    sleepy: { PARAM_MOUTH_FORM_01: -0.2, PARAM_BROW_R_FORM: -0.3, PARAM_BROW_L_FORM: -0.3, PARAM_EYE_R_SMILE: -0.3, PARAM_EYE_L_SMILE: -0.3, PARAM_EYE_FORM: 0.5, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
    bow: { PARAM_MOUTH_FORM_01: 0.45, PARAM_BROW_R_FORM: 0.15, PARAM_BROW_L_FORM: 0.15, PARAM_EYE_R_SMILE: 0.6, PARAM_EYE_L_SMILE: 0.6, PARAM_EYE_FORM: 0.2, PARAM_CHEEK_01: 0.12, PARAM_TEAR_01: 0 },
    thinking: { PARAM_MOUTH_FORM_01: -0.25, PARAM_BROW_R_FORM: -0.35, PARAM_BROW_L_FORM: 0.25, PARAM_EYE_R_SMILE: 0, PARAM_EYE_L_SMILE: 0, PARAM_EYE_FORM: -0.2, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
    explain: { PARAM_MOUTH_FORM_01: 0.3, PARAM_BROW_R_FORM: 0.5, PARAM_BROW_L_FORM: 0.5, PARAM_EYE_R_SMILE: 0, PARAM_EYE_L_SMILE: 0, PARAM_EYE_FORM: -0.15, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
    idle: { PARAM_MOUTH_FORM_01: 0, PARAM_BROW_R_FORM: 0, PARAM_BROW_L_FORM: 0, PARAM_EYE_R_SMILE: 0, PARAM_EYE_L_SMILE: 0, PARAM_EYE_FORM: 0, PARAM_CHEEK_01: 0, PARAM_TEAR_01: 0 },
  };

  const AMBIENT_FACE_MAP = {
    none: REM_FACE_MAP.none,
    warm: { PARAM_MOUTH_FORM_01: 0.35, PARAM_BROW_R_FORM: 0.25, PARAM_BROW_L_FORM: 0.25, PARAM_EYE_R_SMILE: 0.20, PARAM_EYE_L_SMILE: 0.20 },
    concerned: { PARAM_MOUTH_FORM_01: -0.28, PARAM_BROW_R_FORM: -0.25, PARAM_BROW_L_FORM: -0.25, PARAM_EYE_FORM: 0.30 },
    pout: { PARAM_MOUTH_FORM_01: -0.45, PARAM_BROW_R_FORM: -0.35, PARAM_BROW_L_FORM: -0.35, PARAM_EYE_R_SMILE: -0.20, PARAM_EYE_L_SMILE: -0.20, PARAM_EYE_FORM: -0.20, PARAM_CHEEK_01: 0.18 },
    shy: { PARAM_MOUTH_FORM_01: -0.20, PARAM_BROW_R_FORM: -0.25, PARAM_BROW_L_FORM: -0.25, PARAM_CHEEK_01: 0.42, PARAM_CHEEK_03: 0.22 },
    focused: { PARAM_MOUTH_FORM_01: -0.18, PARAM_BROW_R_FORM: -0.20, PARAM_BROW_L_FORM: -0.20, PARAM_EYE_FORM: -0.30 },
    sleepy: { PARAM_MOUTH_FORM_01: -0.08, PARAM_BROW_R_FORM: -0.15, PARAM_BROW_L_FORM: -0.15, PARAM_EYE_R_SMILE: -0.15, PARAM_EYE_L_SMILE: -0.15, PARAM_EYE_FORM: 0.25 },
  };

  const REM_HAND_MAP = {
    happy: [{ PARAM_HAND_R_08: 1, PARAM_HAND_L_01: 1 }, { PARAM_HAND_R_08: 1, PARAM_HAND_L_08: 1 }],
    sad: [{ PARAM_HAND_R_08: 1, PARAM_HAND_L_08: 1 }],
    cry: [{ PARAM_HAND_R_08: 1, PARAM_HAND_L_04: 1 }],
    angry: [{ PARAM_HAND_R_07: 1, PARAM_HAND_L_07: 1 }, { PARAM_HAND_R_07: 1, PARAM_HAND_L_07: 1 }],
    surprise: [{ PARAM_HAND_R_04: 1, PARAM_HAND_L_04: 1 }],
    shame: [{ PARAM_HAND_R_05: 1, PARAM_HAND_L_05: 1 }, { PARAM_HAND_R_05: 1, PARAM_HAND_L_05: 1 }],
    upset: [{ PARAM_HAND_R_05: 1, PARAM_HAND_L_07: 1 }],
    serious: [{ PARAM_HAND_R_04: 1, PARAM_HAND_L_04: 1 }],
    proud: [{ PARAM_HAND_R_05: 1, PARAM_HAND_L_01: 1 }],
    doubt: [{ PARAM_HAND_R_07: 1, PARAM_HAND_L_07: 1 }],
    puzzle: [{ PARAM_HAND_R_08: 1, PARAM_HAND_L_01: 1 }],
    appeal: [{ PARAM_HAND_R_04: 1, PARAM_HAND_L_04: 1 }, { PARAM_HAND_R_05: 1, PARAM_HAND_L_05: 1 }, { PARAM_HAND_R_05: 1, PARAM_HAND_L_05: 1 }],
    smile: [{ PARAM_HAND_R_05: 1, PARAM_HAND_L_07: 1 }],
    navi: [{ PARAM_HAND_R_02: 1, PARAM_HAND_L_07: 1 }],
    wave: [{ PARAM_HAND_R_03: 1, PARAM_HAND_L_05: 1 }],
    nod: [{ PARAM_HAND_R_05: 1, PARAM_HAND_L_07: 1 }],
    nervous: [{ PARAM_HAND_R_05: 1, PARAM_HAND_L_05: 1 }],
    sleepy: [{ PARAM_HAND_R_05: 1, PARAM_HAND_L_05: 1 }],
    bow: [{ PARAM_HAND_R_04: 1, PARAM_HAND_L_04: 1 }],
    thinking: [{ PARAM_HAND_R_08: 1, PARAM_HAND_L_05: 1 }],
    explain: [{ PARAM_HAND_R_04: 1, PARAM_HAND_L_07: 1 }],
    idle: [
      { PARAM_HAND_R_05: 1, PARAM_HAND_L_08: 1 },
      { PARAM_HAND_R_05: 1, PARAM_HAND_L_08: 1 },
      { PARAM_HAND_R_05: 1, PARAM_HAND_L_08: 1 },
    ],
  };

  const REM_ARM_ORDER_MAP = {
    happy: [{ r: 1, l: 1 }, { r: 1, l: 1 }],
    sad: [{ r: 1, l: 1 }],
    cry: [{ r: 1, l: 1 }],
    angry: [{ r: 0, l: 0 }, { r: 1, l: 1 }],
    surprise: [{ r: 1, l: 1 }],
    shame: [{ r: 1, l: 1 }, { r: 1, l: 1 }],
    upset: [{ r: 1, l: 0 }],
    serious: [{ r: 1, l: 1 }],
    proud: [{ r: 1, l: 1 }],
    doubt: [{ r: 1, l: 1 }],
    puzzle: [{ r: 1, l: 1 }],
    appeal: [{ r: 1, l: 1 }, { r: 1, l: 1 }, { r: 1, l: 1 }],
    smile: [{ r: 1, l: 1 }],
    navi: [{ r: 1, l: 1 }],
    wave: [{ r: 1, l: 1 }],
    nod: [{ r: 1, l: 1 }],
    nervous: [{ r: 1, l: 1 }],
    sleepy: [{ r: 1, l: 1 }],
    bow: [{ r: 1, l: 1 }],
    thinking: [{ r: 1, l: 1 }],
    explain: [{ r: 1, l: 1 }],
    idle: [{ r: 1, l: 1 }, { r: 1, l: 1 }, { r: 1, l: 1 }],
  };

  const REM_MOTION_MAP = {
    happy: 2, sad: 1, cry: 1, angry: 2, surprise: 1, shame: 2, upset: 1,
    serious: 1, proud: 1, doubt: 1, puzzle: 1, appeal: 3, smile: 1, navi: 1,
    wave: 1, nod: 1, nervous: 1, sleepy: 1, bow: 1, thinking: 1, explain: 1, idle: 3,
  };

  const ALL_HAND_PARAMS = [
    'PARAM_HAND_R_01', 'PARAM_HAND_R_02', 'PARAM_HAND_R_03', 'PARAM_HAND_R_04',
    'PARAM_HAND_R_05', 'PARAM_HAND_R_06', 'PARAM_HAND_R_07', 'PARAM_HAND_R_08',
    'PARAM_HAND_R_09', 'PARAM_HAND_R_10', 'PARAM_HAND_R_11',
    'PARAM_HAND_L_01', 'PARAM_HAND_L_02', 'PARAM_HAND_L_03', 'PARAM_HAND_L_04',
    'PARAM_HAND_L_05', 'PARAM_HAND_L_06', 'PARAM_HAND_L_07', 'PARAM_HAND_L_08',
    'PARAM_HAND_L_09', 'PARAM_HAND_L_10', 'PARAM_HAND_L_11',
  ];

  let remCurrentHandMap = REM_HAND_MAP.idle[0];
  let remCurrentArmOrder = REM_ARM_ORDER_MAP.idle[0];
  let cachedCore = null;
  let paramIndexCache = Object.create(null);
  let allHandIndices = [];
  let activeHandPairs = [];
  let pendingHandPairs = [];
  let pendingArmOrder = REM_ARM_ORDER_MAP.idle[0];
  let handSwitchTimer = 0;
  let hasPlayedMotion = false;
  const HAND_SWITCH_DELAY_SEC = 0.36;
  const IDLE_HAND_SWITCH_DELAY_SEC = 0.45;
  const ARM_SMOOTH_PARAMS = [
    'PARAM_SHOULDER_R_ROTATE',
    'PARAM_ARM_R_ROTATE',
    'PARAM_HAND_R_ROTATE',
    'PARAM_SHOULDER_L_ROTATE',
    'PARAM_ARM_L_ROTATE',
    'PARAM_HAND_L_ROTATE',
  ];
  const ARM_SMOOTH_RATE = 7.5;
  let effectiveArmOrderR = 1;
  let effectiveArmOrderL = 1;
  let armSmoothEntries = [];
  let armSmoothInitialized = false;
  let armSmoothSettling = false;
  let armOrderRIdx = -1;
  let armOrderLIdx = -1;
  let faceParamEntries = [];

  const SPECIAL_FADE_DEFS = [
    { name: 'PARAM_SWEAT', activeFor: (m) => m === 'nervous' },
    { name: 'PARAM_EYE_SCALE', activeFor: (m) => m === 'nervous' },
    { name: 'PARAM_FACE_SHADOW', activeFor: (m) => m === 'angry' },
    { name: 'PARAM_MOUTH_SCALE', activeFor: (m) => m === 'angry' },
  ];
  const RESIDUAL_IDLE_ZERO_PARAMS = [
    'PARAM_BROW_R_X', 'PARAM_BROW_L_X',
    'PARAM_BROW_R_Y', 'PARAM_BROW_L_Y',
    'PARAM_BROW_R_ANGLE', 'PARAM_BROW_L_ANGLE',
    'PARAM_MOUTH_POS_Y', 'PARAM_MOUTH_SCALE_Y',
    'PARAM_POSITION_Y', 'PARAM_BAST_SHAKE',
  ];
  const RESIDUAL_HAIR_PARAMS = [
    'PARAM_HAIR_FRONT', 'PARAM_HAIR_SIDE',
    'PARAM_HAIR_BACK_01', 'PARAM_HAIR_BACK_02', 'PARAM_FLUFFY',
  ];
  let specialFadeEntries = [];
  let residualIdleEntries = [];
  let residualHairEntries = [];

  function getParamIdx(name) {
    let idx = paramIndexCache[name];
    if (idx !== undefined) return idx;
    if (!cachedCore) return -1;
    idx = cachedCore.getParameterIndex(name);
    paramIndexCache[name] = idx;
    return idx;
  }

  function setCoreParamByIdx(idx, value) {
    if (idx < 0 || !cachedCore) return;
    cachedCore.setParameterValueByIndex(idx, value, 1.0);
  }

  function setCoreParam(name, value) {
    const idx = getParamIdx(name);
    if (idx >= 0 && cachedCore) {
      cachedCore.setParameterValueByIndex(idx, value, 1.0);
    }
  }

  function buildHandPairsFromMap(handMap) {
    const pairs = [];
    for (const [name, val] of Object.entries(handMap || {})) {
      const idx = getParamIdx(name);
      if (idx >= 0) pairs.push([idx, val]);
    }
    return pairs;
  }

  function areHandPairsEqual(a, b) {
    if (a.length !== b.length) return false;
    for (let i = 0; i < a.length; i++) {
      const [idx, val] = a[i];
      let matched = false;
      for (let j = 0; j < b.length; j++) {
        if (b[j][0] === idx && b[j][1] === val) {
          matched = true;
          break;
        }
      }
      if (!matched) return false;
    }
    return true;
  }

  function updateActiveHandPairs(immediate, delaySec) {
    const nextPairs = buildHandPairsFromMap(remCurrentHandMap);
    if (immediate || !hasPlayedMotion || activeHandPairs.length === 0) {
      activeHandPairs = nextPairs;
      pendingHandPairs = nextPairs;
      remCurrentArmOrder = pendingArmOrder;
      effectiveArmOrderR = pendingArmOrder.r;
      effectiveArmOrderL = pendingArmOrder.l;
      handSwitchTimer = 0;
      return;
    }
    pendingHandPairs = nextPairs;
    if (areHandPairsEqual(activeHandPairs, nextPairs)) {
      remCurrentArmOrder = pendingArmOrder;
      handSwitchTimer = 0;
    } else {
      // Tunda pergantian sprite tangan sampai pertengahan crossfade lengan agar jari tidak snap sebelum lengan bergerak
      handSwitchTimer = delaySec || HAND_SWITCH_DELAY_SEC;
    }
  }

  function createFadeEntries(names, extrasFn) {
    return names
      .map((name) => ({ idx: getParamIdx(name), value: 0, needsFade: false, ...(extrasFn ? extrasFn(name) : {}) }))
      .filter((entry) => entry.idx >= 0);
  }

  function buildParamCache() {
    cachedCore = model?.internalModel?.coreModel || null;
    paramIndexCache = Object.create(null);
    if (!cachedCore) return;
    for (const name of Object.values(P)) getParamIdx(name);
    allHandIndices = ALL_HAND_PARAMS.map((name) => getParamIdx(name)).filter((idx) => idx >= 0);
    armOrderRIdx = getParamIdx('PARAM_ARM_R_ORDER');
    armOrderLIdx = getParamIdx('PARAM_ARM_L_ORDER');
    armSmoothEntries = ARM_SMOOTH_PARAMS
      .map((name) => ({ idx: getParamIdx(name), value: 0 }))
      .filter((entry) => entry.idx >= 0);
    armSmoothInitialized = false;
    armSmoothSettling = false;
    faceParamEntries = Object.entries(remFaceParams)
      .map(([name, state]) => [getParamIdx(name), state])
      .filter(([idx]) => idx >= 0);
    specialFadeEntries = createFadeEntries(
      SPECIAL_FADE_DEFS.map((d) => d.name),
      (name) => ({ activeFor: SPECIAL_FADE_DEFS.find((d) => d.name === name).activeFor })
    );
    residualIdleEntries = createFadeEntries(RESIDUAL_IDLE_ZERO_PARAMS);
    residualHairEntries = createFadeEntries(RESIDUAL_HAIR_PARAMS);
    updateActiveHandPairs(true);
  }

  function positionModel(m, w, h) {
    const modelH = m.internalModel?.height || 800;
    const scale = (h * 1.40) / modelH;
    m.scale.set(scale);
    m.anchor.set(0.5, 1);
    m.x = w * 0.5;
    m.y = h * 1.44;
  }

  let lastStageW = 0;
  let lastStageH = 0;
  let resizeRafId = 0;

  function resizeStage(force) {
    const w = window.innerWidth || 390;
    const h = window.innerHeight || 480;
    if (!force && w === lastStageW && h === lastStageH) return;
    lastStageW = w;
    lastStageH = h;
    app.renderer.resize(w, h);
    if (model) {
      positionModel(model, w, h);
      if (tickerStarted && !pausedByHost && !document.hidden) {
        updateDynamicFps(true);
        app.render();
      }
    }
  }

  function scheduleResize() {
    if (resizeRafId) return;
    resizeRafId = requestAnimationFrame(() => {
      resizeRafId = 0;
      resizeStage(false);
    });
  }
  window.addEventListener('resize', scheduleResize);

  function scheduleNextBlink() {
    blinkTimer = 2.5 + Math.random() * 3.5;
    blinkState = 'open';
    blinkT = 0;
  }
  scheduleNextBlink();

  let blinkEyeVal = 1;
  let idleBreathVal = 0;

  function tickBlink(delta) {
    const dt = delta / 60;
    blinkTimer -= dt;
    if (blinkState === 'open' && blinkTimer <= 0) { blinkState = 'closing'; blinkT = 0; }
    let eyeVal = 1;
    if (blinkState === 'closing') {
      blinkT += dt / 0.08; eyeVal = Math.max(0, 1 - blinkT);
      if (blinkT >= 1) { blinkState = 'closed'; blinkT = 0; }
    } else if (blinkState === 'closed') {
      blinkT += dt / 0.05; eyeVal = 0;
      if (blinkT >= 1) { blinkState = 'opening'; blinkT = 0; }
    } else if (blinkState === 'opening') {
      blinkT += dt / 0.10; eyeVal = Math.min(1, blinkT);
      if (blinkT >= 1) { scheduleNextBlink(); eyeVal = 1; }
    }
    blinkEyeVal = eyeVal;
  }

  function tickIdle(delta) {
    const dt = delta / 60;
    idleBreath += dt;
    idleHead += dt;
    idleBreathVal = Math.sin(idleBreath * (Math.PI * 2 / 4)) * 0.4;
    idleAngleZ = Math.sin(idleHead * (Math.PI * 2 / 7)) * 4;
  }

  function tickFollow(delta) {
    const dt = delta / 60;
    const lerp = 3.5 * dt;
    smoothCX += (cursorX - smoothCX) * lerp;
    smoothCY += (cursorY - smoothCY) * lerp;
  }

  function tickLipSync(delta) {
    const base = targetMouth > smoothMouth ? 0.42 : 0.12;
    const speed = 1 - Math.pow(1 - base, Math.max(0.25, delta || 1));
    smoothMouth += (targetMouth - smoothMouth) * speed;
  }

  function tickExpression(delta) {
    const stepScale = Math.max(0.25, delta || 1);
    for (const s of Object.values(remFaceParams)) {
      if (s.current !== s.target) {
        const base = Math.abs(s.target) > Math.abs(s.current) ? s.fadeIn : s.fadeOut;
        const speed = 1 - Math.pow(1 - base, stepScale);
        s.current += (s.target - s.current) * speed;
        if (Math.abs(s.current - s.target) < 0.001) s.current = s.target;
      }
    }
  }

  function tickPet(delta) {
    const dt = delta / 60;
    const targetI = petActive ? 1 : 0;
    petIntensity += (targetI - petIntensity) * (petActive ? 4 * dt : 2 * dt);
    if (petIntensity < 0.001) {
      if (petIntensity > 0) {
        petIntensity = 0;
        petBubbleShown = false;
        petHairT = 0;
      }
      return;
    }
    if (petActive) petHairT += dt;
    if (petActive && !petBubbleShown && petHairT > 1.5) {
      petBubbleShown = true;
      bridge?.onPetTriggered?.();
    }
  }

  function tickArmSmoothing() {
    if (!cachedCore || armSmoothEntries.length === 0) return;
    if (!armSmoothInitialized) {
      for (let i = 0; i < armSmoothEntries.length; i++) {
        armSmoothEntries[i].value = cachedCore.getParameterValueByIndex(armSmoothEntries[i].idx);
      }
      armSmoothInitialized = true;
      armSmoothSettling = false;
      return;
    }
    const alpha = 1 - Math.exp(-ARM_SMOOTH_RATE * lastTickDt);
    let settling = false;
    for (let i = 0; i < armSmoothEntries.length; i++) {
      const entry = armSmoothEntries[i];
      const target = cachedCore.getParameterValueByIndex(entry.idx);
      const diff = target - entry.value;
      if (Math.abs(diff) < 0.02) {
        entry.value = target;
      } else {
        entry.value += diff * alpha;
        settling = true;
      }
      cachedCore.setParameterValueByIndex(entry.idx, entry.value, 1.0);
    }
    armSmoothSettling = settling;
  }

  function tickRemHand() {
    if (!cachedCore) return;
    tickArmSmoothing();
    if (handSwitchTimer > 0) {
      handSwitchTimer -= lastTickDt;
      if (handSwitchTimer <= 0) {
        handSwitchTimer = 0;
        activeHandPairs = pendingHandPairs;
        remCurrentArmOrder = pendingArmOrder;
      }
    }
    for (let i = 0; i < allHandIndices.length; i++) {
      cachedCore.setParameterValueByIndex(allHandIndices[i], 0, 1.0);
    }
    for (let i = 0; i < activeHandPairs.length; i++) {
      cachedCore.setParameterValueByIndex(activeHandPairs[i][0], activeHandPairs[i][1], 1.0);
    }
    const armRVal = readCoreParam('PARAM_ARM_R_ROTATE', 10);
    const armLVal = readCoreParam('PARAM_ARM_L_ROTATE', 10);
    effectiveArmOrderR = armRVal > 20 ? 1 : (armRVal < 16 ? remCurrentArmOrder.r : effectiveArmOrderR);
    effectiveArmOrderL = armLVal > 20 ? 1 : (armLVal < 16 ? remCurrentArmOrder.l : effectiveArmOrderL);
    setCoreParamByIdx(armOrderRIdx, effectiveArmOrderR);
    setCoreParamByIdx(armOrderLIdx, effectiveArmOrderL);
  }

  let currentMotion = 'idle';
  let currentIdleIndex = 0;
  const curPose = { angleX: 0, angleY: 0, angleZ: 0, bodyX: 0, breath: 0, eyeX: 0, eyeY: 0, eyeOpen: 1 };
  let poseNeedsBlend = false;
  let eyeFollowNeedsBlend = false;
  let eyeOpenNeedsBlend = false;
  let lastTickDt = 1 / 60;

  function readCoreParam(name, fallback) {
    const idx = getParamIdx(name);
    return idx >= 0 && cachedCore ? cachedCore.getParameterValueByIndex(idx) : fallback;
  }

  function updateFadeEntry(entry, isActive, writeWhenInactive, fadeAlpha) {
    if (isActive) {
      entry.value = cachedCore.getParameterValueByIndex(entry.idx);
      entry.needsFade = Math.abs(entry.value) > 0.001;
      return;
    }
    if (entry.needsFade) {
      entry.value += (0 - entry.value) * fadeAlpha;
      if (Math.abs(entry.value) < 0.002) {
        entry.value = 0;
        entry.needsFade = false;
      }
      cachedCore.setParameterValueByIndex(entry.idx, entry.value, 1.0);
    } else if (writeWhenInactive) {
      cachedCore.setParameterValueByIndex(entry.idx, 0, 1.0);
    }
  }

  function applyModelParams() {
    if (!model || !cachedCore) return;
    const angleX = (smoothCX - 0.5) * 40;
    const angleY = (0.5 - smoothCY) * 30;
    const isMotionActive = currentMotion !== 'idle';
    const fadeAlpha = 1 - Math.exp(-7 * lastTickDt);
    const fastFadeAlpha = 1 - Math.exp(-9 * lastTickDt);

    const idleEyeScale = (currentExpr === 'none' && currentMotion === 'idle' && currentAmbientMood === 'sleepy') ? 0.80 : 1.0;
    const targetEyeOpen = blinkEyeVal * idleEyeScale;
    if (currentMotion === 'sleepy' || currentMotion === 'bow') {
      curPose.eyeOpen = readCoreParam(P.eyeL, curPose.eyeOpen);
      eyeOpenNeedsBlend = true;
    } else if (eyeOpenNeedsBlend) {
      curPose.eyeOpen += (targetEyeOpen - curPose.eyeOpen) * fastFadeAlpha;
      if (Math.abs(targetEyeOpen - curPose.eyeOpen) < 0.005) {
        curPose.eyeOpen = targetEyeOpen;
        eyeOpenNeedsBlend = false;
      }
      setCoreParam(P.eyeR, curPose.eyeOpen);
      setCoreParam(P.eyeL, curPose.eyeOpen);
    } else {
      curPose.eyeOpen = targetEyeOpen;
      setCoreParam(P.eyeR, targetEyeOpen);
      setCoreParam(P.eyeL, targetEyeOpen);
    }

    const targetEyeX = (smoothCX - 0.5) * 2;
    const targetEyeY = (0.5 - smoothCY) * 1.2;
    if (currentMotion === 'nervous' || currentMotion === 'thinking') {
      curPose.eyeX = readCoreParam(P.eyeX, curPose.eyeX);
      curPose.eyeY = readCoreParam(P.eyeY, curPose.eyeY);
      eyeFollowNeedsBlend = true;
    } else if (eyeFollowNeedsBlend) {
      curPose.eyeX += (targetEyeX - curPose.eyeX) * fadeAlpha;
      curPose.eyeY += (targetEyeY - curPose.eyeY) * fadeAlpha;
      if (Math.abs(targetEyeX - curPose.eyeX) < 0.005 && Math.abs(targetEyeY - curPose.eyeY) < 0.005) {
        curPose.eyeX = targetEyeX;
        curPose.eyeY = targetEyeY;
        eyeFollowNeedsBlend = false;
      }
      setCoreParam(P.eyeX, curPose.eyeX);
      setCoreParam(P.eyeY, curPose.eyeY);
    } else {
      curPose.eyeX = targetEyeX;
      curPose.eyeY = targetEyeY;
      setCoreParam(P.eyeX, targetEyeX);
      setCoreParam(P.eyeY, targetEyeY);
    }

    for (let i = 0; i < specialFadeEntries.length; i++) {
      const entry = specialFadeEntries[i];
      updateFadeEntry(entry, entry.activeFor(currentMotion), true, fastFadeAlpha);
    }
    for (let i = 0; i < residualIdleEntries.length; i++) {
      updateFadeEntry(residualIdleEntries[i], isMotionActive, true, fadeAlpha);
    }
    const hairDrivenByMotion = isMotionActive || currentIdleIndex === 0 || petActive || petIntensity >= 0.001;
    for (let i = 0; i < residualHairEntries.length; i++) {
      updateFadeEntry(residualHairEntries[i], hairDrivenByMotion, !hairDrivenByMotion, fadeAlpha);
    }

    if (isMotionActive) {
      curPose.angleX = readCoreParam(P.angleX, curPose.angleX);
      curPose.angleY = readCoreParam(P.angleY, curPose.angleY);
      curPose.angleZ = readCoreParam(P.angleZ, curPose.angleZ);
      curPose.bodyX = readCoreParam(P.bodyX, curPose.bodyX);
      curPose.breath = readCoreParam(P.breath, curPose.breath);
      poseNeedsBlend = true;
    } else {
      const targetAngleZ = idleAngleZ + (petIntensity >= 0.001 ? petIntensity * (4 + Math.sin(petHairT * 1.3) * 1.8) : 0);
      const targetBodyX = angleX * 0.12;
      if (poseNeedsBlend) {
        curPose.angleX += (angleX - curPose.angleX) * fadeAlpha;
        curPose.angleY += (angleY - curPose.angleY) * fadeAlpha;
        curPose.angleZ += (targetAngleZ - curPose.angleZ) * fadeAlpha;
        curPose.bodyX += (targetBodyX - curPose.bodyX) * fadeAlpha;
        curPose.breath += (idleBreathVal - curPose.breath) * fadeAlpha;
        if (
          Math.abs(angleX - curPose.angleX) < 0.05 &&
          Math.abs(angleY - curPose.angleY) < 0.05 &&
          Math.abs(targetAngleZ - curPose.angleZ) < 0.05 &&
          Math.abs(targetBodyX - curPose.bodyX) < 0.05 &&
          Math.abs(idleBreathVal - curPose.breath) < 0.01
        ) {
          poseNeedsBlend = false;
        }
        setCoreParam(P.breath, curPose.breath);
        setCoreParam(P.angleZ, curPose.angleZ);
        setCoreParam(P.angleX, curPose.angleX);
        setCoreParam(P.angleY, curPose.angleY);
        setCoreParam(P.bodyX, curPose.bodyX);
      } else {
        curPose.angleX = angleX;
        curPose.angleY = angleY;
        curPose.angleZ = targetAngleZ;
        curPose.bodyX = targetBodyX;
        curPose.breath = idleBreathVal;
        setCoreParam(P.breath, idleBreathVal);
        setCoreParam(P.angleZ, targetAngleZ);
        setCoreParam(P.angleX, angleX);
        setCoreParam(P.angleY, angleY);
        setCoreParam(P.bodyX, targetBodyX);
      }
    }

    setCoreParam(P.mouthY, smoothMouth);
    const mouthFormVal = isSpeaking ? 0.3 : (petIntensity >= 0.001 ? petIntensity * 0.5 : 0);
    setCoreParam(P.mouthF, mouthFormVal);

    // Terapkan setiap frame (termasuk nilai 0) agar keyframe motion seperti PARAM_CHEEK_01 di idle/appeal tidak menyalakan blush terus
    for (let i = 0; i < faceParamEntries.length; i++) {
      cachedCore.setParameterValueByIndex(faceParamEntries[i][0], faceParamEntries[i][1].current, 1.0);
    }

    if (petIntensity >= 0.001) {
      wasPetting = true;
      setCoreParam(P.eyeLSmile, petIntensity * 0.9);
      setCoreParam(P.eyeRSmile, petIntensity * 0.9);
      setCoreParam(P.hairFL1, Math.sin(petHairT * 3.1) * (petIntensity * 0.5));
      setCoreParam(P.hairSL1, Math.sin(petHairT * 2.3 + 0.3) * (petIntensity * 0.35));
    } else if (wasPetting) {
      wasPetting = false;
      setCoreParam(P.hairFL1, 0);
      setCoreParam(P.hairSL1, 0);
      if (currentExpr === 'none') {
        setCoreParam(P.eyeLSmile, 0);
        setCoreParam(P.eyeRSmile, 0);
      }
    }

    if (nudgeUntil > 0) {
      if (performance.now() < nudgeUntil) {
        setCoreParam(P.angleY, -10);
      } else {
        nudgeUntil = 0;
      }
    }

    tickRemHand();
  }

  let pausedByHost = false;

  function hasActiveFaceTransition() {
    for (const s of Object.values(remFaceParams)) {
      if (s.current !== s.target) return true;
    }
    return false;
  }

  function needsActiveFps() {
    return isSpeaking ||
      targetMouth > 0.005 ||
      smoothMouth > 0.005 ||
      petActive ||
      petIntensity > 0.002 ||
      currentExpr !== 'none' ||
      currentMotion !== 'idle' ||
      handSwitchTimer > 0 ||
      armSmoothSettling ||
      poseNeedsBlend ||
      eyeFollowNeedsBlend ||
      eyeOpenNeedsBlend ||
      blinkState !== 'open' ||
      nudgeUntil > 0 ||
      Math.abs(cursorX - smoothCX) > 0.005 ||
      Math.abs(cursorY - smoothCY) > 0.005 ||
      hasActiveFaceTransition();
  }

  function updateDynamicFps(forceActive) {
    const targetFps = (forceActive || needsActiveFps()) ? ACTIVE_FPS : IDLE_FPS;
    if (app.ticker.maxFPS !== targetFps) {
      app.ticker.maxFPS = targetFps;
    }
  }

  function onTick(delta) {
    if (!model) return;
    lastTickDt = Math.min(0.05, Math.max(0.001, (delta || 1) / 60));
    tickBlink(delta);
    tickIdle(delta);
    tickFollow(delta);
    tickLipSync(delta);
    tickExpression(delta);
    tickPet(delta);
    // Satu ticker tunggal: update internalModel langsung sebelum app.render()
    model.update(app.ticker.deltaMS);
    updateDynamicFps(false);
  }

  function syncHandForMotion(name, idx) {
    remCurrentHandMap = REM_HAND_MAP[name]?.[idx] ?? {};
    pendingArmOrder = REM_ARM_ORDER_MAP[name]?.[idx] ?? { r: 1, l: 1 };
    updateActiveHandPairs(false, name === 'idle' ? IDLE_HAND_SWITCH_DELAY_SEC : HAND_SWITCH_DELAY_SEC);
  }

  const lastMotionIdxByGroup = Object.create(null);

  function onMotionStart(group, idx) {
    if (group === 'idle') {
      currentIdleIndex = typeof idx === 'number' ? idx : 0;
      lastMotionIdxByGroup.idle = currentIdleIndex;
      if (currentMotion !== 'idle') {
        currentMotion = 'idle';
        syncHandForMotion('idle', currentIdleIndex);
      }
    }
  }

  function playRemMotion(name) {
    if (!model) return;
    const count = REM_MOTION_MAP[name];
    if (!count) return;
    currentMotion = name;
    let idx = Math.floor(Math.random() * count);
    if (count > 1 && idx === lastMotionIdxByGroup[name]) {
      idx = (idx + 1 + Math.floor(Math.random() * (count - 1))) % count;
    }
    lastMotionIdxByGroup[name] = idx;
    if (name === 'idle') currentIdleIndex = idx;
    syncHandForMotion(name, idx);
    hasPlayedMotion = true;
    // Gunakan MotionPriority.FORCE (3) agar motion baru langsung menggantikan motion sebelumnya
    try {
      model.motion(name, idx, 3);
    } catch (_) {
      try { model.internalModel.motionManager.startMotion(name, idx, 3); } catch (_2) {}
    }
  }

  function setRemFace(name) {
    const map = (name === 'none' || !name)
      ? (AMBIENT_FACE_MAP[currentAmbientMood] || AMBIENT_FACE_MAP.none)
      : (REM_FACE_MAP[name] || REM_FACE_MAP.none);
    for (const [param, s] of Object.entries(remFaceParams)) {
      s.target = map[param] !== undefined ? map[param] : 0;
    }
  }

  // API dipanggil dari Kotlin Live2DStageController
  window.StageAPI = {
    setExpression: function (name) {
      updateDynamicFps(true);
      const nextExpr = name || 'none';
      if (nextExpr === 'none' && currentExpr === 'none' && currentMotion === 'idle') {
        setRemFace('none');
        return;
      }
      currentExpr = nextExpr;
      if (nextExpr === 'none' && currentMotion === 'idle') {
        // Motion sudah otomatis kembali ke idle saat durasinya habis; cukup fade-out ekspresi wajah
        setRemFace('none');
        return;
      }
      playRemMotion(currentExpr === 'none' ? 'idle' : currentExpr);
      setRemFace(currentExpr);
    },
    setAmbientMood: function (mood) {
      const normalized = (typeof mood === 'string' && Object.prototype.hasOwnProperty.call(AMBIENT_FACE_MAP, mood))
        ? mood
        : 'none';
      if (currentAmbientMood === normalized) return;
      currentAmbientMood = normalized;
      if (currentExpr === 'none') {
        updateDynamicFps(true);
        setRemFace('none');
      }
    },
    playMotion: function (name) {
      updateDynamicFps(true);
      playRemMotion(name || 'idle');
    },
    setMouthOpen: function (level, speaking) {
      targetMouth = Math.max(0, Math.min(1, Number(level) || 0));
      isSpeaking = !!speaking;
      if (isSpeaking || targetMouth > 0.005) {
        updateDynamicFps(true);
      }
    },
    triggerNudge: function () {
      nudgeUntil = performance.now() + 280;
      updateDynamicFps(true);
    },
    resize: resizeStage,
  };

  // Pointer & touch zones
  let tapStartX = 0, tapStartY = 0, tapMoved = false, didPetThisTouch = false;
  const isHead = (y, x) => y < 0.48 && x > 0.12 && x < 0.88;
  const isBody = (y, x) => y >= 0.48 && y < 0.75 && x > 0.15 && x < 0.85;
  const isLeg = (y, x) => y >= 0.75 && y < 0.95 && x > 0.20 && x < 0.80;

  canvas.addEventListener('pointerdown', (e) => {
    updateDynamicFps(true);
    const rect = canvas.getBoundingClientRect();
    const x = (e.clientX - rect.left) / rect.width;
    const y = (e.clientY - rect.top) / rect.height;
    cursorX = Math.max(0, Math.min(1, x));
    cursorY = Math.max(0, Math.min(1, y));
    didPetThisTouch = false;
    if (isHead(y, x)) petActive = true;
    tapStartX = e.clientX;
    tapStartY = e.clientY;
    tapMoved = false;
  });

  canvas.addEventListener('pointermove', (e) => {
    updateDynamicFps(true);
    const rect = canvas.getBoundingClientRect();
    cursorX = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
    cursorY = Math.max(0, Math.min(1, (e.clientY - rect.top) / rect.height));
    if (petBubbleShown) didPetThisTouch = true;
    if (Math.abs(e.clientX - tapStartX) > 16 || Math.abs(e.clientY - tapStartY) > 16) {
      tapMoved = true;
    }
  });

  canvas.addEventListener('pointerup', (e) => {
    const wasPetted = didPetThisTouch || petBubbleShown;
    petActive = false;
    if (blinkState === 'open') blinkTimer = 0;
    if (tapMoved || wasPetted) return;
    const rect = canvas.getBoundingClientRect();
    const x = (e.clientX - rect.left) / rect.width;
    const y = (e.clientY - rect.top) / rect.height;
    if (isHead(y, x)) bridge?.onZoneTapped?.('head');
    else if (isBody(y, x)) bridge?.onZoneTapped?.('body');
    else if (isLeg(y, x)) bridge?.onZoneTapped?.('leg');
  });

  canvas.addEventListener('pointercancel', () => { petActive = false; });

  // Pulihkan stage jika konteks WebGL hilang (mis. tekanan memori GPU saat sub-app terbuka).
  // Tanpa ini, texture PNG model tidak pernah di-upload ulang dan Rem tampil kosong.
  canvas.addEventListener('webglcontextlost', (e) => {
    e.preventDefault();
    try { app.ticker.stop(); } catch (_) {}
    bridge?.onModelError?.('webgl_context_lost');
  }, false);
  canvas.addEventListener('webglcontextrestored', () => {
    window.location.reload();
  }, false);

  document.addEventListener('visibilitychange', () => {
    if (document.hidden) {
      try { app.ticker.stop(); } catch (_) {}
      window.ParticleEngine?.pause?.();
    } else if (!pausedByHost && model && tickerStarted) {
      try {
        const gl = app.renderer.gl;
        if (!gl || (gl.isContextLost && gl.isContextLost())) {
          window.location.reload();
          return;
        }
        resizeStage();
        app.ticker.start();
        window.ParticleEngine?.resume?.();
      } catch (_) {}
    } else if (!pausedByHost) {
      window.ParticleEngine?.resume?.();
    }
  });

  window.StageAPI.pause = function () {
    pausedByHost = true;
    try { app.ticker.stop(); } catch (_) {}
    window.ParticleEngine?.pause?.();
  };
  window.StageAPI.resume = function () {
    pausedByHost = false;
    if (document.hidden) return;
    window.ParticleEngine?.resume?.();
    try {
      const gl = app.renderer.gl;
      if (gl && gl.isContextLost && gl.isContextLost()) {
        window.location.reload();
        return;
      }
      resizeStage();
      app.ticker.start();
    } catch (_) {
      window.location.reload();
    }
  };

  window.StageAPI.setParticle = function (effect, density) {
    window.ParticleEngine?.setConfig?.(effect, density);
  };

  window.StageAPI.setTheme = function (isLight) {
    const light = Boolean(isLight);
    const bgHex = light ? '#F3F5F8' : '#0F0E0C';
    const bgCss = light
      ? 'radial-gradient(circle at 50% 55%, rgba(51, 107, 227, 0.16) 0%, rgba(51, 107, 227, 0.05) 40%, rgba(243, 245, 248, 0) 68%), #F3F5F8'
      : 'radial-gradient(circle at 50% 55%, rgba(91, 156, 246, 0.26) 0%, rgba(91, 156, 246, 0.09) 36%, rgba(15, 14, 12, 0) 64%), #0F0E0C';
    document.documentElement.style.background = bgCss;
    document.body.style.background = bgCss;
    const dimEl = document.getElementById('stage-bg-dim');
    if (dimEl) {
      dimEl.style.background = bgHex;
    }
  };

  window.StageAPI.setBackground = function (url, dimAlpha) {
    const bgEl = document.getElementById('stage-bg');
    const dimEl = document.getElementById('stage-bg-dim');
    if (!bgEl || !dimEl) return;
    if (url && typeof url === 'string' && url.trim()) {
      const safeUrl = url.trim().replace(/"/g, '\\"');
      bgEl.style.backgroundImage = 'url("' + safeUrl + '")';
      bgEl.style.opacity = '1';
      const dim = Math.max(0, Math.min(0.85, Number(dimAlpha) || 0));
      dimEl.style.opacity = String(dim);
    } else {
      bgEl.style.opacity = '0';
      bgEl.style.backgroundImage = 'none';
      dimEl.style.opacity = '0';
    }
  };

  if (typeof ResizeObserver !== 'undefined') {
    new ResizeObserver(() => scheduleResize()).observe(document.documentElement);
  }

  const COSTUME_MODELS = {
    maid: './characters/rem/Character.model3.json',
    swimsuit: './characters/rem_swimsuit/Character.model3.json',
  };
  const CUSTOM_COSTUME_ORIGIN = 'https://appassets.androidplatform.net';

  function resolveCostumeEntry(name, modelUrl) {
    const id = typeof name === 'string' && name.trim() ? name.trim() : 'maid';
    if (Object.prototype.hasOwnProperty.call(COSTUME_MODELS, id)) {
      return { id: id, url: COSTUME_MODELS[id], isCustom: false };
    }
    if (typeof modelUrl === 'string' && modelUrl.trim()) {
      const raw = modelUrl.trim();
      const qIdx = raw.indexOf('?');
      const pathPart = qIdx >= 0 ? raw.slice(0, qIdx) : raw;
      const queryPart = qIdx >= 0 ? raw.slice(qIdx) : '';
      const hasUnsafe = pathPart.includes('..') || pathPart.includes('\\');
      if (!hasUnsafe) {
        if (pathPart.startsWith(CUSTOM_COSTUME_ORIGIN + '/costumes/')) {
          return { id: id, url: pathPart + queryPart, isCustom: true };
        }
        if (pathPart.startsWith('/costumes/')) {
          return { id: id, url: CUSTOM_COSTUME_ORIGIN + pathPart + queryPart, isCustom: true };
        }
      }
    }
    return { id: 'maid', url: COSTUME_MODELS.maid, isCustom: false };
  }

  function reportCostumeLoadError(entry, reason) {
    const msg = String(reason || 'unknown_error');
    const isTransient = msg === 'webgl_context_lost_on_init' ||
      msg === 'webgl_context_lost' ||
      msg === 'renderer_gone';
    if (entry && entry.isCustom && !isTransient) {
      reportError('costume_load_failed:' + entry.id + ':' + msg);
    } else {
      reportError(msg);
    }
  }

  const initParams = new URLSearchParams(window.location.search);
  const initialEntry = resolveCostumeEntry(initParams.get('costume'), initParams.get('modelUrl'));
  let currentCostume = initialEntry.id;
  let currentModelUrl = initialEntry.url;
  let targetEntry = initialEntry;
  let isLoadingModel = false;
  let tickerStarted = false;

  function destroyModelSafely(target, keepModel) {
    if (!target) return;
    const keepTextures = new Set();
    const keepBaseTextures = new Set();
    if (keepModel && Array.isArray(keepModel.textures)) {
      keepModel.textures.forEach((t) => {
        if (!t) return;
        keepTextures.add(t);
        if (t.baseTexture) keepBaseTextures.add(t.baseTexture);
      });
    }
    const ownedTextures = Array.isArray(target.textures) ? target.textures.slice() : [];
    try {
      // Jangan destroy texture lewat Live2DModel.destroy karena kostum hasil deduplikasi
      // dapat berbagi objek Texture/BaseTexture texture_00.png yang sama dari cache PixiJS.
      target.destroy({ children: true, texture: false, baseTexture: false });
    } catch (_) {}
    ownedTextures.forEach((t) => {
      if (!t || keepTextures.has(t)) return;
      const keepBase = Boolean(t.baseTexture && keepBaseTextures.has(t.baseTexture));
      try { t.destroy(!keepBase); } catch (_) {}
    });
  }

  async function loadCostumeModel(entry) {
    const resolved = entry || resolveCostumeEntry('maid', null);
    isLoadingModel = true;
    modelReadySent = false;

    try {
      const { Live2DModel } = PIXI.live2d;
      if (PIXI.live2d.config) {
        // Gunakan fade 900ms (idle) dan 800ms (antar-ekspresi) agar transisi lengan ~24-26° terasa lembut dan tidak menyentak
        PIXI.live2d.config.idleMotionFadingDuration = 900;
        PIXI.live2d.config.motionFadingDuration = 800;
      }
      if (typeof Live2DModel.registerTicker === 'function') {
        Live2DModel.registerTicker(PIXI.Ticker);
      }

      const nextModel = await Live2DModel.from(resolved.url, {
        autoInteract: false,
        autoUpdate: false,
      });

      if (targetEntry.id !== resolved.id || targetEntry.url !== resolved.url) {
        destroyModelSafely(nextModel, model);
        return;
      }

      const gl = app.renderer.gl;
      if (!gl || (gl.isContextLost && gl.isContextLost())) {
        destroyModelSafely(nextModel, model);
        reportError('webgl_context_lost_on_init');
        return;
      }
      if (!nextModel.textures || nextModel.textures.length === 0 || !nextModel.textures.every((t) => t && t.valid)) {
        destroyModelSafely(nextModel, model);
        reportCostumeLoadError(resolved, 'texture_invalid_after_load');
        return;
      }
      if (!nextModel.internalModel || !nextModel.internalModel.width || !nextModel.internalModel.height) {
        destroyModelSafely(nextModel, model);
        reportCostumeLoadError(resolved, 'internal_model_invalid');
        return;
      }

      if (model) {
        try { app.stage.removeChild(model); } catch (_) {}
        try { model.internalModel?.off?.('beforeModelUpdate', applyModelParams); } catch (_) {}
        try { model.internalModel?.motionManager?.off?.('motionStart', onMotionStart); } catch (_) {}
        destroyModelSafely(model, nextModel);
        model = null;
        cachedCore = null;
        poseNeedsBlend = false;
        eyeFollowNeedsBlend = false;
        eyeOpenNeedsBlend = false;
      }

      hasPlayedMotion = false;
      handSwitchTimer = 0;
      currentIdleIndex = 0;
      currentMotion = currentExpr === 'none' ? 'idle' : currentExpr;
      model = nextModel;
      currentCostume = resolved.id;
      currentModelUrl = resolved.url;
      model.autoUpdate = false;
      buildParamCache();
      app.stage.addChild(model);
      model.internalModel.on('beforeModelUpdate', applyModelParams);
      model.internalModel.motionManager?.on?.('motionStart', onMotionStart);
      resizeStage(true);
      playRemMotion(currentExpr === 'none' ? 'idle' : currentExpr);
      setRemFace(currentExpr);

      if (!tickerStarted) {
        app.ticker.add(onTick, null, 0);
        tickerStarted = true;
      }
      updateDynamicFps(true);
      app.render();
      if (pausedByHost || document.hidden) {
        try { app.ticker.stop(); } catch (_) {}
      } else {
        requestAnimationFrame(() => {
          resizeStage(false);
          app.render();
        });
      }

      modelReadySent = true;
      bridge?.onModelReady?.();
    } catch (err) {
      if (targetEntry.id !== resolved.id || targetEntry.url !== resolved.url) {
        return;
      }
      const gl = app.renderer?.gl;
      if (!gl || (gl.isContextLost && gl.isContextLost())) {
        reportError('webgl_context_lost_on_init');
        return;
      }
      reportCostumeLoadError(resolved, err?.message || String(err));
    } finally {
      isLoadingModel = false;
      const targetChanged = targetEntry.id !== currentCostume || targetEntry.url !== currentModelUrl;
      const pendingNewTarget = targetEntry.id !== resolved.id || targetEntry.url !== resolved.url;
      if (targetChanged && (!model || pendingNewTarget)) {
        loadCostumeModel(targetEntry);
      } else if (!targetChanged && model && !modelReadySent) {
        modelReadySent = true;
        bridge?.onModelReady?.();
      }
    }
  }

  window.StageAPI.setCostume = function (name, modelUrl) {
    const next = resolveCostumeEntry(name, modelUrl);
    if (next.id === targetEntry.id && next.url === targetEntry.url && (model || isLoadingModel)) return;
    targetEntry = next;
    if (!isLoadingModel) {
      loadCostumeModel(next);
    }
  };

  function countVisibleAlphaPixels(srcCanvas) {
    const pw = 64;
    const ph = 64;
    const p = document.createElement('canvas');
    p.width = pw;
    p.height = ph;
    try {
      const pctx = p.getContext('2d');
      if (!pctx) return 0;
      pctx.drawImage(srcCanvas, 0, 0, pw, ph);
      const data = pctx.getImageData(0, 0, pw, ph).data;
      let count = 0;
      for (let i = 3; i < data.length; i += 4) {
        if (data[i] > 16) count++;
      }
      return count;
    } finally {
      p.width = 0;
      p.height = 0;
    }
  }

  function readWebGlToCanvas(gl) {
    const glW = gl.drawingBufferWidth || canvas.width || 0;
    const glH = gl.drawingBufferHeight || canvas.height || 0;
    if (glW <= 0 || glH <= 0) return null;
    const pixels = new Uint8Array(glW * glH * 4);
    gl.bindFramebuffer(gl.FRAMEBUFFER, null);
    gl.readPixels(0, 0, glW, glH, gl.RGBA, gl.UNSIGNED_BYTE, pixels);
    const raw = document.createElement('canvas');
    raw.width = glW;
    raw.height = glH;
    const rctx = raw.getContext('2d');
    if (!rctx) {
      raw.width = 0;
      raw.height = 0;
      return null;
    }
    const imgData = rctx.createImageData(glW, glH);
    const rowBytes = glW * 4;
    for (let y = 0; y < glH; y++) {
      const srcOff = (glH - 1 - y) * rowBytes;
      const dstOff = y * rowBytes;
      imgData.data.set(pixels.subarray(srcOff, srcOff + rowBytes), dstOff);
    }
    rctx.putImageData(imgData, 0, 0);
    return raw;
  }

  window.StageAPI.captureCostumeSnapshot = function (requestId, expectedCostumeId) {
    const reqId = String(requestId || '');
    const expectedId = expectedCostumeId ? String(expectedCostumeId) : '';
    const reply = (dataUrl) => {
      try {
        bridge?.onCostumeSnapshot?.(reqId, String(currentCostume || ''), dataUrl || '');
      } catch (_) {}
    };

    let readback = null;
    let out = null;
    let saved = null;
    try {
      const gl = app.renderer?.gl;
      if (!model || isLoadingModel || !gl || (gl.isContextLost && gl.isContextLost())) {
        reply('');
        return;
      }
      if (expectedId && currentCostume !== expectedId) {
        reply('');
        return;
      }
      const w = app.renderer.screen.width || window.innerWidth || 0;
      const h = app.renderer.screen.height || window.innerHeight || 0;
      if (w <= 0 || h <= 0 || !canvas.width || !canvas.height) {
        reply('');
        return;
      }

      saved = {
        x: model.x,
        y: model.y,
        sx: model.scale.x,
        sy: model.scale.y,
        ax: model.anchor.x,
        ay: model.anchor.y,
      };
      const modelW = model.internalModel?.width || w;
      const modelH = model.internalModel?.height || h;
      const fitScale = Math.min((w * 0.90) / modelW, (h * 0.92) / modelH);
      model.scale.set(fitScale);
      model.anchor.set(0.5, 0.5);
      model.x = w * 0.5;
      model.y = h * 0.5;

      if (typeof model.update === 'function') {
        try { model.update(16); } catch (_) {}
      }
      app.render();
      try { gl.finish(); } catch (_) {}

      let sourceCanvas = canvas;
      if (countVisibleAlphaPixels(sourceCanvas) < 16) {
        readback = readWebGlToCanvas(gl);
        if (!readback || countVisibleAlphaPixels(readback) < 16) {
          reply('');
          return;
        }
        sourceCanvas = readback;
      }

      const srcW = sourceCanvas.width;
      const srcH = sourceCanvas.height;
      const maxEdge = 512;
      const scale = Math.min(1, maxEdge / Math.max(srcW, srcH));
      const outW = Math.max(1, Math.round(srcW * scale));
      const outH = Math.max(1, Math.round(srcH * scale));
      out = document.createElement('canvas');
      out.width = outW;
      out.height = outH;
      const ctx = out.getContext('2d');
      if (!ctx) {
        reply('');
        return;
      }
      ctx.fillStyle = '#D8DCE4';
      ctx.fillRect(0, 0, outW, outH);
      ctx.drawImage(sourceCanvas, 0, 0, outW, outH);
      const dataUrl = out.toDataURL('image/jpeg', 0.85);
      reply(dataUrl);
    } catch (_) {
      reply('');
    } finally {
      if (saved && model) {
        try {
          model.scale.set(saved.sx, saved.sy);
          model.anchor.set(saved.ax, saved.ay);
          model.x = saved.x;
          model.y = saved.y;
          app.render();
        } catch (_) {}
      }
      if (readback) {
        readback.width = 0;
        readback.height = 0;
      }
      if (out) {
        out.width = 0;
        out.height = 0;
      }
    }
  };

  loadCostumeModel(initialEntry);
})();
