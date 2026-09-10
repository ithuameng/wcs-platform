import { createApp } from "vue";
import App from "./App.vue";
import "./style.css";
import vTilt from "./directives/vTilt";
import { WebSocketPlugin } from "./services/websocket";

createApp(App)
  .directive("tilt", vTilt)
  .use(WebSocketPlugin)
  .mount("#app");
