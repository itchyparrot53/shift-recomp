// The first thing on the page: floodlights that come on over a car, and smoke that drifts off its tyres. The page works the same without it.

/** Switches the lights on in the stage, as old lamps do, and lets smoke drift over its canvas. */
export function start(stage) {
  const still = matchMedia('(prefers-reduced-motion: reduce)'), canvas = stage.querySelector('canvas'), pen = canvas.getContext('2d');

  // One soft puff, drawn once and used for all.
  const puff = document.createElement('canvas'), soft = puff.getContext('2d');
  puff.width = puff.height = 128;
  const fade = soft.createRadialGradient(64, 64, 0, 64, 64, 64);
  fade.addColorStop(0, 'rgb(225 222 214 / .5)');
  fade.addColorStop(.5, 'rgb(205 203 197 / .16)');
  fade.addColorStop(1, 'rgb(190 190 186 / 0)');
  soft.fillStyle = fade;
  soft.fillRect(0, 0, 128, 128);
  const puffs = Array.from({ length: 26 }, () => ({ age: Math.random(), lift: Math.random(), size: Math.random(), turn: Math.random() * 6 }));

  let before = 0, frame = 0, seen = true;
  function draw(now) {
    const passed = Math.min(.05, (now - before) / 1000), k = Math.min(devicePixelRatio || 1, 1.25), w = Math.round(stage.clientWidth * k), h = Math.round(stage.clientHeight * k);
    before = now;
    if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    pen.clearRect(0, 0, w, h);
    for (const one of puffs) {
      one.age += passed * (.07 + .05 * one.size);
      if (one.age > 1) Object.assign(one, { age: 0, lift: Math.random(), size: Math.random() });
      // From the back wheel, off to the right and up.
      const x = w * (.9 + .16 * one.age), y = h * (.8 - (.12 + .24 * one.lift) * one.age) + Math.sin(one.turn + one.age * 5) * h * .012, size = w * (.05 + (.12 + .1 * one.size) * one.age);
      pen.globalAlpha = Math.sin(one.age * Math.PI) * .42;
      pen.drawImage(puff, x - size, y - size, size * 2, size * 2);
    }
    frame = requestAnimationFrame(draw);
  }
  function run() {
    cancelAnimationFrame(frame);
    if (seen && !document.hidden && !still.matches) { before = performance.now(); frame = requestAnimationFrame(draw); }
    else if (still.matches) pen.clearRect(0, 0, canvas.width, canvas.height);
  }

  // The lamps: a flicker, dark again, then on.
  const lit = on => stage.classList.toggle('lit', on);
  if (still.matches) lit(true);
  else for (const [on, at] of [[true, 350], [false, 430], [true, 620], [false, 690], [true, 980]]) setTimeout(lit, at, on);

  new IntersectionObserver(([e]) => { seen = e.isIntersecting; run(); }).observe(stage);
  document.addEventListener('visibilitychange', run);
  still.addEventListener('change', run);
  run();
}
