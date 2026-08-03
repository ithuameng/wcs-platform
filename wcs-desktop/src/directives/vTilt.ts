import type { Directive } from "vue";

interface TiltState {
  el: HTMLElement;
  onMove: (e: MouseEvent) => void;
  onLeave: () => void;
  onEnter: () => void;
}

const tiltMap = new WeakMap<HTMLElement, TiltState>();

function createTiltState(el: HTMLElement): TiltState {
  const onMove = (e: MouseEvent) => {
    const rect = el.getBoundingClientRect();
    const x = e.clientX - rect.left;
    const y = e.clientY - rect.top;
    const centerX = rect.width / 2;
    const centerY = rect.height / 2;
    const rotateX = ((y - centerY) / centerY) * -6; // -6 ~ 6 deg
    const rotateY = ((x - centerX) / centerX) * 6;  // -6 ~ 6 deg
    el.style.transition = "transform 0.1s ease-out, box-shadow 0.2s ease";
    el.style.transform = `perspective(800px) rotateX(${rotateX}deg) rotateY(${rotateY}deg) scale3d(1.02, 1.02, 1.02)`;
    el.style.boxShadow = `0 20px 50px rgba(0,0,0,0.18), 0 0 30px rgba(var(--primary-rgb, 37,99,235), 0.08)`;
  };

  const onLeave = () => {
    el.style.transition = "transform 0.5s ease, box-shadow 0.5s ease";
    el.style.transform = "perspective(800px) rotateX(0) rotateY(0) scale3d(1, 1, 1)";
    el.style.boxShadow = "";
  };

  const onEnter = () => {
    el.style.transition = "transform 0.15s ease-out";
  };

  return { el, onMove, onLeave, onEnter };
}

const vTilt: Directive = {
  mounted(el: HTMLElement) {
    el.style.willChange = "transform, box-shadow";
    const state = createTiltState(el);
    tiltMap.set(el, state);
    el.addEventListener("mousemove", state.onMove);
    el.addEventListener("mouseleave", state.onLeave);
    el.addEventListener("mouseenter", state.onEnter);
  },
  unmounted(el: HTMLElement) {
    const state = tiltMap.get(el);
    if (state) {
      el.removeEventListener("mousemove", state.onMove);
      el.removeEventListener("mouseleave", state.onLeave);
      el.removeEventListener("mouseenter", state.onEnter);
      tiltMap.delete(el);
    }
  },
};

export default vTilt;
