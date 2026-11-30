(() => {
  const STORAGE_KEY = "nexus_ai_web_state_v1";

  const DEFAULT_STUDIO_HTML = `<!DOCTYPE html>
<html lang="es">
<head>
  <meta charset="UTF-8" />
  <style>
    body {
      margin: 0;
      min-height: 100vh;
      display: grid;
      place-items: center;
      font-family: system-ui, sans-serif;
      background: linear-gradient(135deg, #eff6ff, #dbeafe);
      color: #0f172a;
    }
    .card {
      padding: 28px;
      border-radius: 24px;
      background: rgba(255,255,255,0.78);
      backdrop-filter: blur(18px);
      border: 1px solid rgba(255,255,255,0.9);
      box-shadow: 0 18px 40px rgba(37,99,235,0.18);
      text-align: center;
    }
    button {
      margin-top: 12px;
      padding: 10px 18px;
      border-radius: 999px;
      border: none;
      background: #2563eb;
      color: white;
      font-weight: 600;
      cursor: pointer;
    }
  </style>
</head>
<body>
  <div class="card">
    <h2>NE&gt;&lt;US Web Studio</h2>
    <p>Edita el código HTML/CSS/JS y observa el resultado en vivo.</p>
    <button onclick="document.querySelector('p').textContent='¡Liquid Glass funcionando en vivo!'">
      Probar interactividad
    </button>
  </div>
</body>
</html>`;

  const state = loadState();

  function loadState() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (raw) return JSON.parse(raw);
    } catch (_) {}
    return {
      authenticated: false,
      devMode: false,
      userLabel: "Usuario",
      theme: "light",
      accent: "blue",
      fontScale: 100,
      mode: "RESEARCH",
      webSearch: false,
      deepResearch: false,
      geminiKey: "",
      studioCode: DEFAULT_STUDIO_HTML,
      threads: [],
      activeThreadId: null
    };
  }

  function saveState() {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    } catch (_) {}
  }

  let pendingAttachments = [];
  let recognition = null;
  let isListening = false;

  // DOM refs
  const authGate = document.getElementById("auth-gate");
  const appShell = document.getElementById("app-shell");
  const devBadge = document.getElementById("dev-badge");
  const sessionUserLabel = document.getElementById("session-user-label");
  const messagesList = document.getElementById("messages-list");
  const emptyChatState = document.getElementById("empty-chat-state");
  const starterCards = document.getElementById("starter-cards");
  const emptyGreeting = document.getElementById("empty-greeting");
  const promptInput = document.getElementById("prompt-input");
  const attachmentsStrip = document.getElementById("attachments-strip");
  const dragOverlay = document.getElementById("drag-overlay");
  const codeEditorTextarea = document.getElementById("code-editor-textarea");
  const livePreviewFrame = document.getElementById("live-preview-frame");
  const libraryList = document.getElementById("library-threads-list");
  const toolsModal = document.getElementById("tools-modal");
  const geminiKeyInput = document.getElementById("gemini-key-input");

  const STARTERS_BY_MODE = {
    RESEARCH: [
      "Investiga y compara las últimas novedades de Android 16 y WebAssembly",
      "Redacta una especificación técnica clara para una app multiplataforma",
      "Resume las mejores prácticas para interfaces Liquid Glass"
    ],
    DATA: [
      "Analiza estos ingresos: Q1 120k, Q2 145k, Q3 138k, Q4 192k y proyecta el siguiente año",
      "Detecta anomalías en estas latencias API: 12, 14, 15, 89, 13 ms"
    ],
    IMAGE: [
      "Describe un concepto visual estilo Liquid Glass azul claro minimalista",
      "Analiza los colores y composición de la imagen que acabo de soltar"
    ],
    CODE: [
      "Crea una landing page interactiva con barra Liquid Glass en HTML y CSS",
      "Genera un panel de métricas responsive con JavaScript puro"
    ]
  };

  function applyTheme() {
    document.documentElement.setAttribute("data-theme", state.theme || "light");
    document.documentElement.setAttribute("data-accent", state.accent || "blue");
    document.documentElement.style.setProperty("--font-scale", ((state.fontScale || 100) / 100).toString());

    document.querySelectorAll("[data-theme-set]").forEach((b) => {
      b.classList.toggle("active", b.dataset.themeSet === state.theme);
    });
    document.querySelectorAll("[data-accent-set]").forEach((b) => {
      b.classList.toggle("active", b.dataset.accentSet === state.accent);
    });
    const range = document.getElementById("font-scale-range");
    const val = document.getElementById("font-scale-val");
    if (range) range.value = state.fontScale || 100;
    if (val) val.textContent = `${state.fontScale || 100}%`;
  }

  function syncAuthView() {
    if (state.authenticated) {
      authGate.classList.add("hidden");
      appShell.classList.remove("hidden");
      devBadge.classList.toggle("hidden", !state.devMode);
      sessionUserLabel.textContent = state.devMode ? "Sesión: Modo Developer" : `Sesión: ${state.userLabel}`;
    } else {
      authGate.classList.remove("hidden");
      appShell.classList.add("hidden");
    }
  }

  function getActiveThread() {
    if (!state.activeThreadId) return null;
    return state.threads.find((t) => t.id === state.activeThreadId) || null;
  }

  function ensureThread(firstPrompt) {
    let thread = getActiveThread();
    if (!thread) {
      thread = {
        id: "thr_" + Date.now(),
        title: (firstPrompt || "Nueva conversación").slice(0, 48),
        updatedAt: new Date().toLocaleString(),
        messages: []
      };
      state.threads.unshift(thread);
      state.activeThreadId = thread.id;
    }
    return thread;
  }

  function renderStarters() {
    const greetings = {
      RESEARCH: "¡Hola! Qué bueno verte por aquí",
      DATA: "Vamos a explorar tus datos",
      IMAGE: "¿Qué creamos juntos hoy?",
      CODE: "¿Qué programamos juntos hoy?"
    };
    emptyGreeting.textContent = greetings[state.mode] || greetings.RESEARCH;
    const list = STARTERS_BY_MODE[state.mode] || STARTERS_BY_MODE.RESEARCH;
    starterCards.innerHTML = "";
    list.forEach((text) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "starter-btn";
      btn.textContent = text;
      btn.addEventListener("click", () => {
        promptInput.value = text;
        sendCurrentPrompt();
      });
      starterCards.appendChild(btn);
    });
  }

  function renderAttachments() {
    if (pendingAttachments.length === 0) {
      attachmentsStrip.classList.add("hidden");
      attachmentsStrip.innerHTML = "";
      return;
    }
    attachmentsStrip.classList.remove("hidden");
    attachmentsStrip.innerHTML = "";
    pendingAttachments.forEach((att, idx) => {
      const chip = document.createElement("div");
      chip.className = "attach-chip";
      if (att.dataUrl && att.type.startsWith("image/")) {
        const img = document.createElement("img");
        img.src = att.dataUrl;
        img.alt = att.name;
        chip.appendChild(img);
      }
      const nameSpan = document.createElement("span");
      nameSpan.textContent = att.name;
      chip.appendChild(nameSpan);

      const rm = document.createElement("button");
      rm.type = "button";
      rm.className = "icon-btn-sm";
      rm.style.width = "22px";
      rm.style.height = "22px";
      rm.textContent = "✕";
      rm.addEventListener("click", () => {
        pendingAttachments.splice(idx, 1);
        renderAttachments();
      });
      chip.appendChild(rm);
      attachmentsStrip.appendChild(chip);
    });
  }

  function renderMessages() {
    const thread = getActiveThread();
    if (!thread || thread.messages.length === 0) {
      emptyChatState.classList.remove("hidden");
      messagesList.classList.add("hidden");
      messagesList.innerHTML = "";
      renderStarters();
      return;
    }
    emptyChatState.classList.add("hidden");
    messagesList.classList.remove("hidden");
    messagesList.innerHTML = "";

    thread.messages.forEach((msg) => {
      const row = document.createElement("div");
      row.className = `msg-row ${msg.role === "user" ? "user" : "assistant"}`;

      if (msg.role !== "user") {
        const av = document.createElement("div");
        av.className = "msg-avatar";
        av.textContent = "><";
        row.appendChild(av);
      }

      const bubble = document.createElement("div");
      bubble.className = "msg-bubble";

      if (msg.attachments && msg.attachments.length > 0) {
        const attWrap = document.createElement("div");
        attWrap.className = "msg-attachments";
        msg.attachments.forEach((att) => {
          if (att.dataUrl && att.type.startsWith("image/")) {
            const img = document.createElement("img");
            img.src = att.dataUrl;
            img.alt = att.name;
            img.className = "msg-thumb";
            attWrap.appendChild(img);
          } else {
            const pill = document.createElement("span");
            pill.className = "msg-file-pill";
            pill.textContent = `📎 ${att.name}`;
            attWrap.appendChild(pill);
          }
        });
        bubble.appendChild(attWrap);
      }

      const codeRegex = /```(\w+)?\n([\s\S]*?)```/g;
      let lastIdx = 0;
      let match;
      const content = msg.content || "";
      while ((match = codeRegex.exec(content)) !== null) {
        if (match.index > lastIdx) {
          const textNode = document.createTextNode(content.slice(lastIdx, match.index));
          bubble.appendChild(textNode);
        }
        const lang = match[1] || "html";
        const code = match[2];
        const card = document.createElement("div");
        card.className = "code-block-card";

        const header = document.createElement("div");
        header.className = "code-block-header";
        header.innerHTML = `<span>${lang.toUpperCase()}</span>`;

        const openBtn = document.createElement("button");
        openBtn.type = "button";
        openBtn.className = "btn-primary-sm";
        openBtn.textContent = "Abrir en Studio";
        openBtn.addEventListener("click", () => {
          state.studioCode = code;
          codeEditorTextarea.value = code;
          saveState();
          switchTab("view-studio");
          updateStudioPreview();
        });
        header.appendChild(openBtn);

        const pre = document.createElement("pre");
        pre.textContent = code;
        card.appendChild(header);
        card.appendChild(pre);
        bubble.appendChild(card);
        lastIdx = match.index + match[0].length;
      }
      if (lastIdx < content.length) {
        bubble.appendChild(document.createTextNode(content.slice(lastIdx)));
      }

      row.appendChild(bubble);
      messagesList.appendChild(row);
    });

    const scrollBox = document.getElementById("chat-drop-zone");
    scrollBox.scrollTop = scrollBox.scrollHeight;
  }

  function renderLibrary() {
    libraryList.innerHTML = "";
    if (state.threads.length === 0) {
      const empty = document.createElement("div");
      empty.className = "thread-card";
      empty.innerHTML = "<strong>Sin conversaciones guardadas</strong><p class='muted-text'>Empieza un chat y se guardará automáticamente aquí.</p>";
      libraryList.appendChild(empty);
      return;
    }
    state.threads.forEach((thr) => {
      const card = document.createElement("div");
      card.className = "thread-card";
      card.innerHTML = `<strong>${escapeHtml(thr.title)}</strong><p class="muted-text">${thr.messages.length} mensajes · ${escapeHtml(thr.updatedAt)}</p>`;
      card.addEventListener("click", () => {
        state.activeThreadId = thr.id;
        saveState();
        renderMessages();
        switchTab("view-chat");
      });
      libraryList.appendChild(card);
    });
  }

  function escapeHtml(str) {
    return String(str).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  }

  async function queryAiOrLocal(promptText, attachments) {
    const apiKey = (state.geminiKey || "").trim();
    if (apiKey) {
      const model = document.getElementById("model-select").value || "gemini-2.5-flash";
      const parts = [{ text: `[Modo: ${state.mode}] ${promptText}` }];
      attachments.forEach((a) => {
        if (a.dataUrl && a.type.startsWith("image/")) {
          const base64 = a.dataUrl.split(",")[1];
          if (base64) {
            parts.push({ inline_data: { mime_type: a.type, data: base64 } });
          }
        }
      });
      const res = await fetch(
        `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(apiKey)}`,
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ contents: [{ parts }] })
        }
      );
      if (!res.ok) {
        throw new Error(`HTTP ${res.status}`);
      }
      const data = await res.json();
      const reply = data?.candidates?.[0]?.content?.parts?.map((p) => p.text || "").join("") || "";
      if (reply) return reply;
    }

    // Local helpful workspace response when no Gemini API key is set in web settings
    if (state.mode === "CODE" || /html|web|app|código/i.test(promptText)) {
      return `He preparado una plantilla web interactiva con barra Liquid Glass en el Studio para tu solicitud:\n\n\`\`\`html\n${DEFAULT_STUDIO_HTML}\n\`\`\`\n\nPuedes abrirla en la pestaña **Código** o pulsar **Abrir en Studio** arriba. Si quieres respuestas generativas de Gemini en vivo en la web, añade tu API key en **Ajustes → Conexión API Gemini**.`;
    }
    const attachNote = attachments.length > 0 ? `\n\nArchivos recibidos (${attachments.length}): ${attachments.map((a) => a.name).join(", ")}.` : "";
    return `Consulta registrada en tu bóveda local (${state.mode}).${attachNote}\n\nPara activar respuestas generativas reales desde el navegador web, introduce tu clave de Gemini API en **Ajustes** (en la app Android ya funciona de forma nativa con Firebase AI Logic).`;
  }

  async function sendCurrentPrompt() {
    const text = promptInput.value.trim();
    if (!text && pendingAttachments.length === 0) return;

    const attachmentsCopy = [...pendingAttachments];
    pendingAttachments = [];
    renderAttachments();
    promptInput.value = "";

    const thread = ensureThread(text || attachmentsCopy[0]?.name);
    thread.messages.push({
      role: "user",
      content: text,
      attachments: attachmentsCopy
    });
    thread.updatedAt = new Date().toLocaleString();
    saveState();
    renderMessages();

    try {
      const reply = await queryAiOrLocal(text, attachmentsCopy);
      thread.messages.push({ role: "assistant", content: reply });
    } catch (err) {
      thread.messages.push({
        role: "assistant",
        content: `No se pudo completar la petición remota (${err.message}). Revisa tu clave en Ajustes o tu conexión.`
      });
    }
    thread.updatedAt = new Date().toLocaleString();
    saveState();
    renderMessages();
    renderLibrary();
  }

  function handleFiles(fileList) {
    Array.from(fileList || []).forEach((file) => {
      const reader = new FileReader();
      reader.onload = () => {
        pendingAttachments.push({
          name: file.name,
          type: file.type || "application/octet-stream",
          dataUrl: typeof reader.result === "string" ? reader.result : null
        });
        renderAttachments();
      };
      if (file.type.startsWith("image/")) {
        reader.readAsDataURL(file);
      } else {
        reader.readAsText(file);
      }
    });
  }

  function switchTab(tabId) {
    document.querySelectorAll(".tab-view").forEach((view) => {
      view.classList.toggle("active", view.id === tabId);
    });
    document.querySelectorAll(".dock-item").forEach((btn) => {
      btn.classList.toggle("active", btn.dataset.tab === tabId);
    });
    if (tabId === "view-library") renderLibrary();
    if (tabId === "view-studio") {
      codeEditorTextarea.value = state.studioCode || DEFAULT_STUDIO_HTML;
      updateStudioPreview();
    }
  }

  function updateStudioPreview() {
    livePreviewFrame.srcdoc = codeEditorTextarea.value || DEFAULT_STUDIO_HTML;
  }

  function downloadFile(filename, content, mime = "text/html") {
    const blob = new Blob([content], { type: mime });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  }

  // Event bindings
  document.getElementById("btn-enter-google").addEventListener("click", () => {
    state.authenticated = true;
    state.devMode = false;
    state.userLabel = "Usuario NE><US";
    saveState();
    syncAuthView();
    renderMessages();
  });

  document.getElementById("btn-enter-dev").addEventListener("click", () => {
    state.authenticated = true;
    state.devMode = true;
    saveState();
    syncAuthView();
    renderMessages();
  });

  document.getElementById("btn-sign-out").addEventListener("click", () => {
    state.authenticated = false;
    saveState();
    syncAuthView();
  });

  document.querySelectorAll(".dock-item").forEach((btn) => {
    btn.addEventListener("click", () => switchTab(btn.dataset.tab));
  });

  document.querySelectorAll(".mode-pill[data-mode]").forEach((pill) => {
    pill.addEventListener("click", () => {
      state.mode = pill.dataset.mode;
      document.querySelectorAll(".mode-pill[data-mode]").forEach((p) => p.classList.toggle("active", p === pill));
      saveState();
      renderStarters();
    });
  });

  document.getElementById("btn-new-thread").addEventListener("click", () => {
    state.activeThreadId = null;
    saveState();
    renderMessages();
  });

  document.getElementById("btn-web-search").addEventListener("click", (e) => {
    state.webSearch = !state.webSearch;
    e.currentTarget.classList.toggle("active", state.webSearch);
    saveState();
  });

  document.getElementById("btn-deep-research").addEventListener("click", (e) => {
    state.deepResearch = !state.deepResearch;
    e.currentTarget.classList.toggle("active", state.deepResearch);
    saveState();
  });

  document.getElementById("btn-send").addEventListener("click", sendCurrentPrompt);
  promptInput.addEventListener("keydown", (e) => {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      sendCurrentPrompt();
    }
  });

  document.getElementById("btn-attach-file").addEventListener("click", () => document.getElementById("file-input").click());
  document.getElementById("btn-attach-image").addEventListener("click", () => document.getElementById("image-input").click());
  document.getElementById("file-input").addEventListener("change", (e) => handleFiles(e.target.files));
  document.getElementById("image-input").addEventListener("change", (e) => handleFiles(e.target.files));

  document.getElementById("btn-export-bundle").addEventListener("click", () => {
    downloadFile("nexus_web_project.html", state.studioCode || DEFAULT_STUDIO_HTML, "text/html");
  });

  // Drag & Drop support
  window.addEventListener("dragover", (e) => {
    e.preventDefault();
    if (state.authenticated) dragOverlay.classList.remove("hidden");
  });
  window.addEventListener("dragleave", (e) => {
    if (e.clientX <= 0 || e.clientY <= 0 || e.clientX >= window.innerWidth || e.clientY >= window.innerHeight) {
      dragOverlay.classList.add("hidden");
    }
  });
  window.addEventListener("drop", (e) => {
    e.preventDefault();
    dragOverlay.classList.add("hidden");
    if (!state.authenticated) return;
    if (e.dataTransfer?.files?.length) {
      handleFiles(e.dataTransfer.files);
    } else {
      const droppedText = e.dataTransfer?.getData("text/plain");
      if (droppedText) {
        promptInput.value = (promptInput.value ? promptInput.value + "\n" : "") + droppedText;
      }
    }
  });

  // Voice Dictation
  const voiceBtn = document.getElementById("btn-voice-input");
  voiceBtn.addEventListener("click", () => {
    const SpeechRec = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRec) {
      alert("Tu navegador no soporta reconocimiento de voz Web Speech API.");
      return;
    }
    if (isListening && recognition) {
      recognition.stop();
      return;
    }
    recognition = new SpeechRec();
    recognition.lang = "es-ES";
    recognition.onstart = () => {
      isListening = true;
      voiceBtn.classList.add("listening");
    };
    recognition.onresult = (event) => {
      const transcript = event.results?.[0]?.[0]?.transcript || "";
      if (transcript) promptInput.value = (promptInput.value ? promptInput.value + " " : "") + transcript;
    };
    recognition.onend = () => {
      isListening = false;
      voiceBtn.classList.remove("listening");
    };
    recognition.start();
  });

  // Studio controls
  document.getElementById("studio-tab-editor").addEventListener("click", () => {
    document.getElementById("studio-tab-editor").classList.add("active");
    document.getElementById("studio-tab-preview").classList.remove("active");
    document.getElementById("studio-editor-pane").classList.add("active");
    document.getElementById("studio-preview-pane").classList.remove("active");
  });
  document.getElementById("studio-tab-preview").addEventListener("click", () => {
    document.getElementById("studio-tab-preview").classList.add("active");
    document.getElementById("studio-tab-editor").classList.remove("active");
    document.getElementById("studio-preview-pane").classList.add("active");
    document.getElementById("studio-editor-pane").classList.remove("active");
    updateStudioPreview();
  });
  codeEditorTextarea.addEventListener("input", () => {
    state.studioCode = codeEditorTextarea.value;
    saveState();
  });
  document.getElementById("btn-studio-reset").addEventListener("click", () => {
    state.studioCode = DEFAULT_STUDIO_HTML;
    codeEditorTextarea.value = DEFAULT_STUDIO_HTML;
    saveState();
    updateStudioPreview();
  });
  document.getElementById("btn-studio-download").addEventListener("click", () => {
    downloadFile("nexus_studio_app.html", codeEditorTextarea.value || DEFAULT_STUDIO_HTML);
  });

  // Settings controls
  document.querySelectorAll("[data-theme-set]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.theme = btn.dataset.themeSet;
      saveState();
      applyTheme();
    });
  });
  document.querySelectorAll("[data-accent-set]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.accent = btn.dataset.accentSet;
      saveState();
      applyTheme();
    });
  });
  document.getElementById("font-scale-range").addEventListener("input", (e) => {
    state.fontScale = Number(e.target.value);
    saveState();
    applyTheme();
  });
  document.getElementById("btn-quick-theme").addEventListener("click", () => switchTab("view-settings"));

  if (geminiKeyInput) geminiKeyInput.value = state.geminiKey || "";
  document.getElementById("btn-save-key").addEventListener("click", () => {
    state.geminiKey = geminiKeyInput.value.trim();
    saveState();
    alert("Clave guardada localmente en este navegador.");
  });

  // Tools modal
  const openTools = () => toolsModal.classList.remove("hidden");
  const closeTools = () => toolsModal.classList.add("hidden");
  document.getElementById("btn-tools-open").addEventListener("click", openTools);
  document.getElementById("btn-open-tools-sub").addEventListener("click", openTools);
  document.getElementById("btn-tools-close").addEventListener("click", closeTools);
  toolsModal.addEventListener("click", (e) => {
    if (e.target === toolsModal) closeTools();
  });
  document.querySelectorAll(".tool-card").forEach((card) => {
    card.addEventListener("click", () => {
      promptInput.value = card.dataset.toolPrompt + " ";
      closeTools();
      switchTab("view-chat");
      promptInput.focus();
    });
  });

  // Register Service Worker if supported
  if ("serviceWorker" in navigator) {
    navigator.serviceWorker.register("sw.js").catch(() => {});
  }

  // Init
  applyTheme();
  syncAuthView();
  renderMessages();
  renderLibrary();
  codeEditorTextarea.value = state.studioCode || DEFAULT_STUDIO_HTML;
})();
