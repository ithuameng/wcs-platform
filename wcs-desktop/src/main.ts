import { createApp } from "vue";
import App from "./App.vue";
import "./style.css";
import vTilt from "./directives/vTilt";

createApp(App).directive("tilt", vTilt).mount("#app");
