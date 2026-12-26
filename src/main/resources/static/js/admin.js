(function () {
  "use strict";

  const TOKEN_KEY = "labjc_admin_jwt";
  const USER_KEY = "labjc_admin_user";

  const loginView = document.getElementById("loginView");
  const dashboardView = document.getElementById("dashboardView");
  const btnLogout = document.getElementById("btnLogout");
  const loginForm = document.getElementById("loginForm");
  const loginError = document.getElementById("loginError");
  const adminFeedback = document.getElementById("adminFeedback");

  let cachedPosts = [];
  let cachedApps = [];
  let cachedMessages = [];
  let postModal = null;
  let appModal = null;
  let previewMode = false;

  function getToken() {
    return sessionStorage.getItem(TOKEN_KEY);
  }

  function setSession(token, username) {
    sessionStorage.setItem(TOKEN_KEY, token);
    sessionStorage.setItem(USER_KEY, username || "admin");
  }

  function clearSession() {
    sessionStorage.removeItem(TOKEN_KEY);
    sessionStorage.removeItem(USER_KEY);
  }

  function escapeHtml(str) {
    if (str === null || str === undefined) return "";
    return String(str)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function formatDateTime(iso) {
    if (!iso) return "—";
    try {
      const d = new Date(iso);
      return d.toLocaleString("es-ES", {
        day: "2-digit",
        month: "2-digit",
        year: "numeric",
        hour: "2-digit",
        minute: "2-digit",
      });
    } catch {
      return iso;
    }
  }

  function showFeedback(message, type) {
    adminFeedback.className = "alert alert-" + (type || "success") + " mb-4";
    adminFeedback.textContent = message;
    adminFeedback.classList.remove("d-none");
    window.clearTimeout(adminFeedback._timer);
    adminFeedback._timer = window.setTimeout(() => {
      adminFeedback.classList.add("d-none");
    }, 4500);
  }

  async function apiFetch(url, options) {
    const token = getToken();
    const opts = Object.assign({ headers: {} }, options || {});
    opts.headers = Object.assign(
      { "Content-Type": "application/json" },
      opts.headers || {}
    );
    if (token) {
      opts.headers["Authorization"] = "Bearer " + token;
    }
    const res = await fetch(url, opts);
    if (res.status === 401 || res.status === 403) {
      clearSession();
      renderAuthState();
      throw new Error("Sesión caducada o no autorizada. Vuelve a iniciar sesión.");
    }
    if (res.status === 204) {
      return null;
    }
    const text = await res.text();
    const data = text ? JSON.parse(text) : null;
    if (!res.ok) {
      throw new Error((data && data.error) || "Error en la operación (" + res.status + ")");
    }
    return data;
  }

  function renderAuthState() {
    const loggedIn = Boolean(getToken());
    loginView.classList.toggle("d-none", loggedIn);
    dashboardView.classList.toggle("d-none", !loggedIn);
    btnLogout.classList.toggle("d-none", !loggedIn);

    if (loggedIn) {
      document.getElementById("currentAdminUser").textContent =
        sessionStorage.getItem(USER_KEY) || "admin";
      loadAllData();
    }
  }

  async function loadAllData() {
    try {
      const [overview, totalStats, dailyStats, posts, apps, messages] =
        await Promise.all([
          apiFetch("/api/admin/overview"),
          apiFetch("/api/admin/stats/downloads/total"),
          apiFetch("/api/admin/stats/downloads/daily"),
          apiFetch("/api/admin/posts"),
          apiFetch("/api/admin/apps"),
          apiFetch("/api/admin/messages"),
        ]);

      cachedPosts = posts || [];
      cachedApps = apps || [];
      cachedMessages = messages || [];

      renderOverview(overview);
      renderStats(totalStats || [], dailyStats || []);
      renderPosts(cachedPosts);
      renderApps(cachedApps);
      renderMessages(cachedMessages);
    } catch (err) {
      showFeedback(err.message || "No se pudieron cargar los datos.", "danger");
    }
  }

  function renderOverview(ov) {
    if (!ov) return;
    document.getElementById("kpiVisits").textContent = ov.totalVisits ?? 0;
    document.getElementById("kpiDownloads").textContent = ov.totalDownloads ?? 0;
    document.getElementById("kpiApps").textContent =
      (ov.activeAppsCount ?? 0) + " / " + (ov.totalAppsCount ?? 0);
    document.getElementById("kpiUnread").textContent = ov.unreadMessages ?? 0;

    document.getElementById("badgePostsCount").textContent = ov.totalPosts ?? 0;
    document.getElementById("badgeAppsCount").textContent = ov.totalAppsCount ?? 0;
    document.getElementById("badgeUnreadCount").textContent = ov.unreadMessages ?? 0;

    const sw = document.getElementById("downloadsSwitchBadge");
    if (ov.downloadsEnabled) {
      sw.textContent = "ACTIVADO";
      sw.className = "tech-badge ms-1";
    } else {
      sw.textContent = "DESACTIVADO";
      sw.className = "tech-badge tech-badge-amber ms-1";
    }
  }

  function renderStats(totalStats, dailyStats) {
    const totalEl = document.getElementById("statsTotalContainer");
    if (!totalStats.length) {
      totalEl.innerHTML =
        '<p class="text-muted small mb-0">Todavía no hay descargas registradas en <code>download_log</code>.</p>';
    } else {
      const maxVal = Math.max(...totalStats.map((s) => Number(s.total) || 0), 1);
      totalEl.innerHTML = totalStats
        .map((s) => {
          const pct = Math.round(((Number(s.total) || 0) / maxVal) * 100);
          return `
            <div>
              <div class="d-flex justify-content-between small mb-1">
                <strong class="text-dark">${escapeHtml(s.app)}</strong>
                <span class="font-mono text-muted">${escapeHtml(s.total)}</span>
              </div>
              <div class="progress" style="height: 8px; background: var(--labjc-cream-warm)">
                <div class="progress-bar" role="progressbar" style="width: ${pct}%; background-color: var(--labjc-cyan)"></div>
              </div>
            </div>
          `;
        })
        .join("");
    }

    const dailyBody = document.getElementById("statsDailyBody");
    if (!dailyStats.length) {
      dailyBody.innerHTML =
        '<tr><td colspan="3" class="text-muted small">Sin descargas diarias registradas todavía.</td></tr>';
    } else {
      dailyBody.innerHTML = dailyStats
        .slice(0, 25)
        .map(
          (row) => `
          <tr>
            <td class="font-mono small">${escapeHtml(row.fecha)}</td>
            <td>${escapeHtml(row.app)}</td>
            <td class="text-end font-mono fw-semibold">${escapeHtml(row.total)}</td>
          </tr>`
        )
        .join("");
    }
  }

  function renderPosts(posts) {
    const container = document.getElementById("postsListContainer");
    if (!posts.length) {
      container.innerHTML =
        '<div class="lab-card p-4 text-center text-muted small">Aún no hay entradas en el blog.</div>';
      return;
    }
    container.innerHTML = posts
      .map(
        (p) => `
        <article class="lab-card lab-card-amber">
          <div class="lab-card-body py-3">
            <div class="d-flex flex-wrap align-items-start justify-content-between gap-3">
              <div>
                <div class="card-meta mb-1">
                  <span>#${escapeHtml(p.id)}</span>
                  <span>&middot;</span>
                  <span>${escapeHtml(formatDateTime(p.createdAt))}</span>
                </div>
                <h3 class="h5 fw-bold mb-1">${escapeHtml(p.title)}</h3>
                <p class="small text-muted mb-0">${escapeHtml(p.excerpt || "")}</p>
              </div>
              <div class="d-flex flex-wrap gap-2 flex-shrink-0">
                <a class="btn btn-outline-navy btn-sm" href="/blog/${encodeURIComponent(p.id)}" target="_blank" rel="noopener noreferrer">Ver</a>
                <button type="button" class="btn btn-primary btn-sm" data-action="edit-post" data-id="${escapeHtml(p.id)}">Editar</button>
                <button type="button" class="btn btn-outline-danger btn-sm" data-action="delete-post" data-id="${escapeHtml(p.id)}">Borrar</button>
              </div>
            </div>
          </div>
        </article>`
      )
      .join("");
  }

  function renderApps(apps) {
    const container = document.getElementById("appsListContainer");
    if (!apps.length) {
      container.innerHTML =
        '<div class="col-12"><div class="lab-card p-4 text-center text-muted small">No hay aplicaciones registradas.</div></div>';
      return;
    }
    container.innerHTML = apps
      .map((app) => {
        const active = Boolean(app.activo);
        const badgeClass = active ? "tech-badge" : "tech-badge tech-badge-amber";
        const badgeLabel = active ? "Publicada" : "Oculta";
        const toggleLabel = active ? "Ocultar" : "Publicar";
        const toggleClass = active ? "btn-soft-amber" : "btn-primary";
        return `
          <div class="col-12 col-md-6">
            <article class="lab-card ${active ? "lab-card-accent" : ""}">
              <div class="lab-card-body">
                <div class="d-flex align-items-center justify-content-between gap-2 mb-2">
                  <span class="${badgeClass}">${badgeLabel}</span>
                  <span class="font-mono small text-muted">${escapeHtml(app.downloadCount)} descargas</span>
                </div>
                <h3 class="h5 fw-bold mb-1">${escapeHtml(app.appName)}</h3>
                <p class="small text-muted mb-2">${escapeHtml(app.description)}</p>
                <div class="font-mono small text-muted mb-3">Archivo: <code>${escapeHtml(app.fileName)}</code></div>
                <div class="mt-auto d-flex flex-wrap gap-2">
                  <button type="button" class="btn ${toggleClass} btn-sm" data-action="toggle-app" data-id="${escapeHtml(app.id)}">${toggleLabel}</button>
                  <button type="button" class="btn btn-outline-navy btn-sm" data-action="edit-app" data-id="${escapeHtml(app.id)}">Editar</button>
                </div>
              </div>
            </article>
          </div>`;
      })
      .join("");
  }

  function renderMessages(messages) {
    const container = document.getElementById("messagesListContainer");
    if (!messages.length) {
      container.innerHTML =
        '<div class="lab-card p-4 text-center text-muted small">No hay mensajes recibidos todavía.</div>';
      return;
    }
    container.innerHTML = messages
      .map((m) => {
        const unread = !m.read;
        return `
          <article class="lab-card ${unread ? "lab-card-amber" : ""}">
            <div class="lab-card-body">
              <div class="d-flex flex-wrap align-items-center justify-content-between gap-2 mb-2">
                <div class="d-flex align-items-center gap-2 flex-wrap">
                  <span class="${unread ? "tech-badge tech-badge-amber" : "tech-badge"}">
                    ${unread ? "Sin leer" : "Leído"}
                  </span>
                  <strong>${escapeHtml(m.senderName)}</strong>
                  <a class="small" href="mailto:${encodeURIComponent(m.senderEmail || "")}">${escapeHtml(m.senderEmail)}</a>
                </div>
                <span class="font-mono small text-muted">${escapeHtml(formatDateTime(m.sentAt))}</span>
              </div>

              <p class="mb-3" style="white-space: pre-wrap">${escapeHtml(m.message)}</p>

              <div class="d-flex flex-wrap align-items-center justify-content-between gap-2 pt-2 border-top">
                <div class="font-mono text-muted" style="font-size: 0.74rem">
                  IP: ${escapeHtml(m.clientIp || "—")}
                  ${m.userAgent ? " · UA: " + escapeHtml(m.userAgent.slice(0, 70)) : ""}
                </div>
                <div class="d-flex gap-2">
                  <button type="button" class="btn btn-outline-navy btn-sm" data-action="toggle-read" data-id="${escapeHtml(m.id)}">
                    ${unread ? "Marcar leído" : "Marcar sin leer"}
                  </button>
                  <button type="button" class="btn btn-outline-danger btn-sm" data-action="delete-message" data-id="${escapeHtml(m.id)}">
                    Borrar
                  </button>
                </div>
              </div>
            </div>
          </article>`;
      })
      .join("");
  }

  // ── EVENTOS: LOGIN & LOGOUT ───────────────────────────────────────

  loginForm.addEventListener("submit", async function (e) {
    e.preventDefault();
    loginError.classList.add("d-none");
    const username = document.getElementById("adminUsername").value.trim();
    const password = document.getElementById("adminPassword").value;
    const submitBtn = document.getElementById("btnLoginSubmit");
    submitBtn.disabled = true;

    try {
      const res = await fetch("/api/admin/auth/login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username, password }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok || !data.token) {
        loginError.textContent = data.error || "Credenciales incorrectas";
        loginError.classList.remove("d-none");
        return;
      }
      setSession(data.token, data.username || username);
      document.getElementById("adminPassword").value = "";
      renderAuthState();
    } catch {
      loginError.textContent = "Error de conexión con el servidor.";
      loginError.classList.remove("d-none");
    } finally {
      submitBtn.disabled = false;
    }
  });

  btnLogout.addEventListener("click", function () {
    clearSession();
    renderAuthState();
  });

  document.getElementById("btnRefreshAll").addEventListener("click", loadAllData);

  // ── EVENTOS: EDITOR DE BLOG ───────────────────────────────────────

  function setPostPreviewMode(enabled) {
    previewMode = Boolean(enabled);
    const textarea = document.getElementById("postEditContent");
    const preview = document.getElementById("postPreviewBox");
    const btn = document.getElementById("btnTogglePreview");
    if (!textarea || !preview || !btn) return;
    if (previewMode) {
      preview.innerHTML = textarea.value;
      textarea.classList.add("d-none");
      preview.classList.remove("d-none");
      btn.textContent = "Volver al código HTML";
    } else {
      preview.classList.add("d-none");
      textarea.classList.remove("d-none");
      btn.textContent = "Vista previa";
    }
  }

  function openPostModal(post) {
    setPostPreviewMode(false);
    document.getElementById("modalPostEditorLabel").textContent = post
      ? "Editar entrada #" + post.id
      : "Nueva entrada del blog";
    document.getElementById("postEditId").value = post ? post.id : "";
    document.getElementById("postEditTitle").value = post ? post.title : "";
    document.getElementById("postEditContent").value = post ? post.content : "";
    postModal.show();
  }

  document.getElementById("btnNewPost").addEventListener("click", () => openPostModal(null));

  document.addEventListener("click", function (e) {
    const toggleBtn = e.target.closest("#btnTogglePreview");
    if (toggleBtn) {
      e.preventDefault();
      setPostPreviewMode(!previewMode);
    }
  });

  document.getElementById("postEditorForm").addEventListener("submit", async function (e) {
    e.preventDefault();
    const id = document.getElementById("postEditId").value;
    const title = document.getElementById("postEditTitle").value.trim();
    const content = document.getElementById("postEditContent").value.trim();

    try {
      if (id) {
        await apiFetch("/api/admin/posts/" + encodeURIComponent(id), {
          method: "PUT",
          body: JSON.stringify({ title, content }),
        });
        showFeedback("Entrada actualizada correctamente.", "success");
      } else {
        await apiFetch("/api/admin/posts", {
          method: "POST",
          body: JSON.stringify({ title, content }),
        });
        showFeedback("Nueva entrada publicada.", "success");
      }
      postModal.hide();
      await loadAllData();
    } catch (err) {
      showFeedback(err.message, "danger");
    }
  });

  // ── EVENTOS: EDITOR DE APPS ───────────────────────────────────────

  function openAppModal(app) {
    document.getElementById("modalAppEditorLabel").textContent = app
      ? "Editar app #" + app.id
      : "Nueva aplicación";
    document.getElementById("appEditId").value = app ? app.id : "";
    document.getElementById("appEditName").value = app ? app.appName : "";
    document.getElementById("appEditDescription").value = app ? app.description : "";
    document.getElementById("appEditFileName").value = app ? app.fileName : "";
    document.getElementById("appEditActivo").checked = app ? Boolean(app.activo) : false;
    appModal.show();
  }

  document.getElementById("btnNewApp").addEventListener("click", () => openAppModal(null));

  document.getElementById("appEditorForm").addEventListener("submit", async function (e) {
    e.preventDefault();
    const id = document.getElementById("appEditId").value;
    const payload = {
      appName: document.getElementById("appEditName").value.trim(),
      description: document.getElementById("appEditDescription").value.trim(),
      fileName: document.getElementById("appEditFileName").value.trim(),
      activo: document.getElementById("appEditActivo").checked,
    };

    try {
      if (id) {
        await apiFetch("/api/admin/apps/" + encodeURIComponent(id), {
          method: "PUT",
          body: JSON.stringify(payload),
        });
        showFeedback("Aplicación actualizada.", "success");
      } else {
        await apiFetch("/api/admin/apps", {
          method: "POST",
          body: JSON.stringify(payload),
        });
        showFeedback("Aplicación creada.", "success");
      }
      appModal.hide();
      await loadAllData();
    } catch (err) {
      showFeedback(err.message, "danger");
    }
  });

  // ── DELEGACIÓN DE ACCIONES EN LISTADOS ────────────────────────────

  dashboardView.addEventListener("click", async function (e) {
    const btn = e.target.closest("button[data-action]");
    if (!btn) return;
    const action = btn.getAttribute("data-action");
    const id = btn.getAttribute("data-id");

    try {
      if (action === "edit-post") {
        const post = cachedPosts.find((p) => String(p.id) === String(id));
        if (post) openPostModal(post);
      } else if (action === "delete-post") {
        if (!window.confirm("¿Seguro que quieres borrar esta entrada del blog?")) return;
        await apiFetch("/api/admin/posts/" + encodeURIComponent(id), { method: "DELETE" });
        showFeedback("Entrada eliminada.", "success");
        await loadAllData();
      } else if (action === "toggle-app") {
        await apiFetch("/api/admin/apps/" + encodeURIComponent(id) + "/toggle", { method: "PATCH" });
        showFeedback("Estado de la aplicación actualizado.", "success");
        await loadAllData();
      } else if (action === "edit-app") {
        const app = cachedApps.find((a) => String(a.id) === String(id));
        if (app) openAppModal(app);
      } else if (action === "toggle-read") {
        await apiFetch("/api/admin/messages/" + encodeURIComponent(id) + "/read", { method: "PATCH" });
        await loadAllData();
      } else if (action === "delete-message") {
        if (!window.confirm("¿Seguro que quieres borrar este mensaje?")) return;
        await apiFetch("/api/admin/messages/" + encodeURIComponent(id), { method: "DELETE" });
        showFeedback("Mensaje eliminado.", "success");
        await loadAllData();
      }
    } catch (err) {
      showFeedback(err.message, "danger");
    }
  });

  // ── INICIALIZACIÓN ────────────────────────────────────────────────

  document.addEventListener("DOMContentLoaded", function () {
    postModal = new bootstrap.Modal(document.getElementById("modalPostEditor"));
    appModal = new bootstrap.Modal(document.getElementById("modalAppEditor"));
    renderAuthState();
  });
})();
