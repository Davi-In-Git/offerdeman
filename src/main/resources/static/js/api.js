const API_BASE = '/api';

/* ===== Voltar a página para o ponto exato onde a pessoa estava =====
   O conteúdo chega depois (fetch), então o navegador tentava voltar com a página ainda curta e parava no topo.
   Aqui a posição de cada visita fica no sessionStorage e é reaplicada enquanto a página cresce, até assentar
   ou até a pessoa mexer na rolagem. Páginas com filtros também guardam o que estava escolhido:
     aoSairGuardar(() => ({ mes: 5 }))   e, ao abrir,   estadoAoVoltar()?.mes   (null se não veio do "voltar"). */
const VISITA_CHAVE = 'od-visita:' + (window.navigation?.currentEntry?.key || location.pathname + location.search);
const TIPO_NAVEGACAO = performance.getEntriesByType('navigation')[0]?.type;
let visitaGuardada = null;
if (TIPO_NAVEGACAO === 'back_forward' || TIPO_NAVEGACAO === 'reload') {
    try { visitaGuardada = JSON.parse(sessionStorage.getItem(VISITA_CHAVE)); } catch (e) { /* começa do topo */ }
}
let rolagemAlvo = visitaGuardada ? visitaGuardada.y : null; // não nulo = ainda voltando para o lugar
let coletarEstado = () => null;

function aoSairGuardar(fn) { coletarEstado = fn; }
function estadoAoVoltar() { return TIPO_NAVEGACAO === 'back_forward' && visitaGuardada ? visitaGuardada.estado : null; }

window.addEventListener('pagehide', () => {
    try {
        sessionStorage.setItem(VISITA_CHAVE, JSON.stringify({ y: rolagemAlvo ?? window.scrollY, estado: coletarEstado() }));
    } catch (e) { /* sem espaço: só não volta para o lugar */ }
});

if (rolagemAlvo !== null) {
    history.scrollRestoration = 'manual';
    const PRAZO_MS = 15000, ASSENTOU_MS = 2500; // prazo folgado: a primeira resposta do servidor pode demorar
    const gestos = ['wheel', 'touchstart', 'pointerdown', 'keydown'];
    let quieto = null;
    const aplicar = () => {
        if (rolagemAlvo === null) return;
        window.scrollTo({ top: rolagemAlvo, behavior: 'instant' });
        clearTimeout(quieto);
        if (Math.abs(window.scrollY - rolagemAlvo) <= 1) quieto = setTimeout(terminar, ASSENTOU_MS);
    };
    const observador = new ResizeObserver(aplicar);
    const terminar = () => {
        rolagemAlvo = null;
        history.scrollRestoration = 'auto';
        observador.disconnect();
        clearTimeout(quieto);
        gestos.forEach(g => window.removeEventListener(g, terminar, true));
    };
    gestos.forEach(g => window.addEventListener(g, terminar, { capture: true, passive: true }));
    observador.observe(document.body);
    aplicar();
    setTimeout(terminar, PRAZO_MS);
}

function applyTheme(theme) {
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem('theme', theme);
}

function initTheme() {
    const saved = localStorage.getItem('theme') || 'light';
    applyTheme(saved);
}

// ── Detecção automática de dispositivo (mobile / tablet / desktop + touch) ──
// Permite adaptar animações, blur, espaçamentos e interação para celular com fluidez real.
function atualizarDispositivo() {
    const w = window.innerWidth || document.documentElement.clientWidth || 1024;
    const coarse = !!(window.matchMedia && window.matchMedia('(pointer: coarse)').matches);
    const touch = coarse || ('ontouchstart' in window) || (navigator.maxTouchPoints > 0);
    const device = (w <= 768 || (coarse && w <= 900)) ? 'mobile' : (w <= 1024 ? 'tablet' : 'desktop');
    document.documentElement.dataset.device = device;
    document.documentElement.dataset.touch = touch ? 'true' : 'false';
    return device;
}
function ehMobile() {
    return document.documentElement.dataset.device === 'mobile';
}
function sistemaDispositivo() {
    return {
        device: document.documentElement.dataset.device || atualizarDispositivo(),
        touch: document.documentElement.dataset.touch === 'true'
    };
}

initTheme();
atualizarDispositivo();
window.addEventListener('resize', atualizarDispositivo, { passive: true });
window.addEventListener('orientationchange', () => setTimeout(atualizarDispositivo, 120), { passive: true });

async function apiRequest(endpoint, options = {}) {
    const token = localStorage.getItem('token');
    const headers = { 'Content-Type': 'application/json', ...options.headers };
    if (token) headers['Authorization'] = `Bearer ${token}`;

    const res = await fetch(`${API_BASE}${endpoint}`, { ...options, headers });

    if (res.status === 401 || res.status === 403) {
        const body = await res.json().catch(() => null);
        if (body && body.codigo === 'CONTA_SUSPENSA') {
            localStorage.removeItem('token');
            localStorage.removeItem('user');
            sessionStorage.removeItem('adminCienciaOk');
            try { sessionStorage.setItem('contaSuspensaInfo', JSON.stringify(body)); } catch (e) {}
            if (!location.pathname.endsWith('/conta-suspensa.html') && !options.skipAuthRedirect) {
                window.location.href = '/pages/conta-suspensa.html';
            }
            const falhaSusp = new Error(body.message || 'Sua conta foi suspensa da plataforma');
            falhaSusp.codigo = 'CONTA_SUSPENSA';
            falhaSusp.suspensao = body;
            throw falhaSusp;
        }
        if (!options.skipAuthRedirect) {
            localStorage.removeItem('token');
            localStorage.removeItem('user');
            window.location.href = '/pages/login.html';
        }
        throw new Error((body && body.message) || 'Sessão expirada');
    }

    if (!res.ok) {
        const error = await res.json().catch(() => ({ message: 'Erro no servidor' }));
        if (error.errors) {
            const msgs = Object.values(error.errors).join('; ');
            throw new Error(msgs || `Erro ${res.status}`);
        }
        const falha = new Error(error.message || `Erro ${res.status}`);
        falha.codigo = error.codigo;           // ex.: CADASTRO_INCOMPLETO (HTTP 409)
        falha.pendencias = error.pendencias;
        throw falha;
    }

    if (res.status === 204) return null;
    return res.json();
}

// ── Serviços (categorias) ──
// A lista de serviços do site vem do back-end (GET /api/categorias), então nenhuma tela precisa ter
// sua própria cópia: [{ value, label, icone, destaque }]. É buscada uma vez por página.
let categoriasCache = null;
function carregarCategorias() {
    if (!categoriasCache) {
        categoriasCache = apiRequest('/categorias', { skipAuthRedirect: true })
            .catch(err => { categoriasCache = null; throw err; });
    }
    return categoriasCache;
}

// Acrescenta todos os serviços como <option> de um <select> (mantém as opções que já existirem nele)
async function preencherCategorias(select) {
    if (!select) return;
    try {
        const categorias = await carregarCategorias();
        categorias.forEach(c => {
            const opt = document.createElement('option');
            opt.value = c.value;
            opt.dataset.label = c.label;
            opt.textContent = c.icone + ' ' + c.label;
            select.appendChild(opt);
        });
    } catch (err) {
        const opt = document.createElement('option');
        opt.disabled = true;
        opt.textContent = 'Não foi possível carregar os serviços';
        select.appendChild(opt);
    }
}

// Descobre qual serviço a pessoa quis dizer ao digitar na busca (ex.: "pedreiro", "ar condicionado"),
// comparando com o nome de todos os serviços sem diferenciar maiúsculas nem acentos. '' = nenhum.
async function acharServicoPorTexto(texto) {
    const normalizar = s => s.toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/[^a-z0-9]+/g, ' ').trim();
    const busca = normalizar(texto || '');
    if (!busca) return '';
    try {
        const categorias = await carregarCategorias();
        const achado = categorias.find(c => {
            const nome = normalizar(c.label);
            return nome === busca || (busca.length >= 3 && (nome.includes(busca) || busca.includes(nome)));
        });
        return achado ? achado.value : '';
    } catch (err) {
        return '';
    }
}

// Menu que abre ao passar o mouse em "Explorar": serviços em destaque + link para ver todos.
// O HTML de cada página traz uma versão fixa (usada se este pedido falhar); aqui ela é trocada pela lista atual.
async function preencherMenuExplorar() {
    const menu = document.querySelector('header nav .nav-dropdown > .dropdown-menu');
    if (!menu) return;
    try {
        const categorias = await carregarCategorias();
        let html = '<div class="dropdown-header"><span class="dd-name">Serviços</span></div>';
        categorias.filter(c => c.destaque).forEach(c => {
            html += '<a class="dropdown-item" href="/pages/explorar.html?categoria=' + c.value + '">' + c.icone + ' ' + c.label + '</a>';
        });
        // O link para a lista completa só faz sentido quando existe serviço fora dos destaques
        if (categorias.some(c => !c.destaque)) {
            html += '<a class="dropdown-item" href="/pages/explorar.html?todos=1" style="border-top:1px solid var(--gray-100);margin-top:4px;font-weight:600;color:var(--primary)">📋 Ver todos os serviços</a>';
        }
        menu.innerHTML = html;
    } catch (err) { /* mantém a lista fixa do HTML */ }
}

// Atalhos de serviço da página inicial e do painel (elementos com data-atalhos-servicos): monta a esteira
// horizontal em linha única rolando devagar para a direita com todos os serviços (sem poluir a tela).
// Se o pedido falhar, ficam os botões fixos do HTML.
document.addEventListener('DOMContentLoaded', async () => {
    const caixas = document.querySelectorAll('[data-atalhos-servicos]');
    if (!caixas.length) return;
    try {
        const categorias = await carregarCategorias();
        if (!categorias.length) return;
        caixas.forEach(caixa => {
            const montarGrupo = (clone) => {
                const grupo = document.createElement('div');
                grupo.className = 'servicos-grupo';
                if (clone) grupo.setAttribute('aria-hidden', 'true');
                categorias.forEach(c => {
                    const a = document.createElement('a');
                    a.href = '/pages/explorar.html?categoria=' + encodeURIComponent(c.value);
                    a.className = 'categoria-btn';
                    if (clone) a.tabIndex = -1;
                    const ic = document.createElement('span');
                    ic.className = 'cat-icone';
                    ic.setAttribute('aria-hidden', 'true');
                    ic.textContent = c.icone;
                    const lb = document.createElement('span');
                    lb.textContent = c.label;
                    a.append(ic, lb);
                    grupo.appendChild(a);
                });
                return grupo;
            };

            caixa.innerHTML = '';
            caixa.classList.add('servicos-marquee');
            const pista = document.createElement('div');
            pista.className = 'servicos-track';
            pista.append(montarGrupo(false), montarGrupo(true));
            caixa.appendChild(pista);

            // No celular, tocar pausa brevemente para facilitar o clique em qualquer chip
            let pausaTimer = null;
            caixa.addEventListener('touchstart', () => {
                clearTimeout(pausaTimer);
                caixa.classList.add('pausado');
            }, { passive: true });
            const soltar = () => {
                clearTimeout(pausaTimer);
                pausaTimer = setTimeout(() => caixa.classList.remove('pausado'), 1200);
            };
            caixa.addEventListener('touchend', soltar, { passive: true });
            caixa.addEventListener('touchcancel', soltar, { passive: true });
        });
    } catch (err) { /* mantém os botões fixos do HTML */ }
});

// Preenche um <select> com todos os locais do DF (GET /api/regioes), agrupados por Região Administrativa
// (ex.: Taguatinga > Norte / Sul / Centro). Mantém as <option> que já existirem no select (como
// "Todas as regiões"). Devolve uma Promise: quem precisa selecionar um valor depois
// (select.value = ...) deve esperar (await) ela terminar antes.
async function preencherRegioes(select) {
    if (!select) return;
    try {
        const regioes = await apiRequest('/regioes', { skipAuthRedirect: true });

        // A lista já vem ordenada, com os locais de um mesmo grupo seguidos.
        const grupos = [];
        regioes.forEach(r => {
            const ultimo = grupos[grupos.length - 1];
            if (ultimo && ultimo.nome === r.grupo) ultimo.itens.push(r);
            else grupos.push({ nome: r.grupo, itens: [r] });
        });

        grupos.forEach(g => {
            // Grupo com um só local vira uma opção simples; com vários, vira um <optgroup>.
            const destino = g.itens.length > 1 ? document.createElement('optgroup') : select;
            if (destino !== select) destino.label = g.nome;
            g.itens.forEach(r => {
                const opt = document.createElement('option');
                opt.value = r.value;
                opt.textContent = r.label;
                destino.appendChild(opt);
            });
            if (destino !== select) select.appendChild(destino);
        });
    } catch (err) {
        const opt = document.createElement('option');
        opt.disabled = true;
        opt.textContent = 'Não foi possível carregar as regiões';
        select.appendChild(opt);
    }
}

// ── Seletor de áreas de atendimento (usado pelo prestador) ──
// Desenha dentro de "container" as caixinhas para o prestador marcar onde atende: todo o DF,
// regiões inteiras (ex.: toda Taguatinga) e/ou locais específicos (ex.: Samambaia Sul).
// "inicial" é opcional e tem o mesmo formato que o back-end devolve:
// { atendeTodoDf, regioesInteiras, locais }. Devolve uma Promise (espere antes de ler os valores).
async function montarSeletorAreas(container, inicial) {
    const ini = inicial || {};
    const gruposMarcados = new Set(ini.regioesInteiras || []);
    const locaisMarcados = new Set(ini.locais || []);

    let regioes;
    try {
        regioes = await apiRequest('/regioes', { skipAuthRedirect: true });
    } catch (err) {
        container.textContent = 'Não foi possível carregar os locais. Recarregue a página.';
        return;
    }

    // A lista já vem ordenada, com os locais de um mesmo grupo seguidos.
    const grupos = [];
    regioes.forEach(r => {
        const ultimo = grupos[grupos.length - 1];
        if (ultimo && ultimo.chave === r.grupoKey) ultimo.itens.push(r);
        else grupos.push({ chave: r.grupoKey, nome: r.grupo, itens: [r] });
    });

    container.innerHTML = '';
    container.classList.add('areas-picker');

    const df = criarCheckboxArea('Todo o Distrito Federal (Brasília inteira)');
    df.label.classList.add('areas-df');
    df.input.dataset.df = '1';
    df.input.checked = !!ini.atendeTodoDf;
    container.appendChild(df.label);

    const lista = document.createElement('div');
    lista.className = 'areas-lista';
    container.appendChild(lista);

    grupos.forEach(g => {
        if (g.itens.length > 1) {
            // Região com subdivisões: uma caixa "toda a região" + uma por local
            const grupo = document.createElement('fieldset');
            grupo.className = 'areas-grupo';
            const legenda = document.createElement('legend');
            legenda.textContent = g.nome;
            grupo.appendChild(legenda);

            const todo = criarCheckboxArea('Toda a região de ' + g.nome);
            todo.label.classList.add('areas-grupo-todo');
            todo.input.dataset.grupo = g.chave;
            todo.input.checked = gruposMarcados.has(g.chave);
            grupo.appendChild(todo.label);

            g.itens.forEach(r => {
                const item = criarCheckboxArea(r.label);
                item.input.dataset.local = r.value;
                item.input.dataset.grupoDoLocal = g.chave;
                item.input.checked = locaisMarcados.has(r.value) && !gruposMarcados.has(g.chave);
                grupo.appendChild(item.label);
            });
            lista.appendChild(grupo);
        } else {
            const r = g.itens[0];
            const item = criarCheckboxArea(r.label);
            item.label.classList.add('areas-solto');
            item.input.dataset.local = r.value;
            item.input.checked = locaisMarcados.has(r.value);
            lista.appendChild(item.label);
        }
    });

    container.addEventListener('change', e => atualizarSeletorAreas(container, e.target));
    atualizarSeletorAreas(container, null);
}

function criarCheckboxArea(texto) {
    const label = document.createElement('label');
    label.className = 'area-item';
    const input = document.createElement('input');
    input.type = 'checkbox';
    label.appendChild(input);
    label.appendChild(document.createTextNode(texto));
    return { label, input };
}

// "Todo o DF" desliga tudo o mais; "toda a região" cobre (e desmarca) os locais daquela região.
function atualizarSeletorAreas(container, alterado) {
    const todoDf = container.querySelector('input[data-df]').checked;

    container.querySelectorAll('input[data-grupo]').forEach(grupo => {
        grupo.disabled = todoDf;
        const locais = container.querySelectorAll('input[data-grupo-do-local="' + grupo.dataset.grupo + '"]');
        locais.forEach(local => {
            if (alterado === grupo && grupo.checked) local.checked = false;
            local.disabled = todoDf || grupo.checked;
        });
    });
    container.querySelectorAll('input[data-local]:not([data-grupo-do-local])').forEach(local => {
        local.disabled = todoDf;
    });
    container.classList.toggle('areas-todo-df', todoDf);
}

// Devolve as escolhas no formato que o back-end espera: { atendeTodoDf, regioesInteiras, locais }
function lerSeletorAreas(container) {
    if (container.querySelector('input[data-df]').checked) {
        return { atendeTodoDf: true, regioesInteiras: [], locais: [] };
    }
    return {
        atendeTodoDf: false,
        regioesInteiras: [...container.querySelectorAll('input[data-grupo]:checked')].map(i => i.dataset.grupo),
        locais: [...container.querySelectorAll('input[data-local]:checked')].filter(i => !i.disabled).map(i => i.dataset.local)
    };
}

// Texto curto do que está marcado (ex.: "Taguatinga (toda a região), Samambaia Sul"), usado no texto da IA
function descreverSeletorAreas(container) {
    if (container.querySelector('input[data-df]').checked) return 'Todo o Distrito Federal';
    const partes = [];
    container.querySelectorAll('input[data-grupo]:checked').forEach(i => {
        partes.push(i.closest('fieldset').querySelector('legend').textContent + ' (toda a região)');
    });
    container.querySelectorAll('input[data-local]:checked').forEach(i => {
        if (!i.disabled) partes.push(i.parentElement.textContent.trim());
    });
    return partes.join(', ');
}

// Aviso no topo das buscas que explica o filtro por local: o cliente vê só quem atende onde ele mora,
// e o visitante (sem conta) vê todos e é convidado a informar o local. Prestadores não veem aviso.
function renderAvisoLocal(elementId) {
    const el = document.getElementById(elementId);
    if (!el) return;
    const token = localStorage.getItem('token');
    const user = JSON.parse(localStorage.getItem('user') || 'null');
    let html = '';

    if (!token || !user) {
        html = '👋 Você está vendo todos os profissionais. <a href="/pages/register.html">Crie sua conta</a> para ver quem atende na sua região.';
    } else if (user.role === 'Cliente' && user.regiaoLabel) {
        html = '📍 Mostrando só os profissionais que atendem <strong>' + escapeHtml(user.regiaoLabel) + '</strong>. <a href="/pages/meu-perfil.html">Alterar meu local</a>';
    } else if (user.role === 'Cliente') {
        html = '📍 Informe onde você mora para ver só os profissionais que atendem o seu local. <a href="/pages/meu-perfil.html">Informar agora</a>';
    }

    el.innerHTML = html;
    el.style.display = html ? 'block' : 'none';
}

function logout() {
    // Encerra a sessão também no servidor. keepalive: o pedido termina mesmo com a página já saindo
    const token = localStorage.getItem('token');
    if (token) fetch(API_BASE + '/auth/logout', { method: 'POST', keepalive: true, headers: { Authorization: 'Bearer ' + token } })
        .catch(() => { /* sem rede: sai daqui do mesmo jeito, e a sessão vence sozinha */ });
    localStorage.removeItem('token');
    localStorage.removeItem('user');
    sessionStorage.removeItem('adminCienciaOk');
    window.location.href = '/';
}

function renderDotsMenu() {
    const nav = document.querySelector('header nav');
    if (!nav) return;
    const user = JSON.parse(localStorage.getItem('user'));
    const isLoggedIn = !!localStorage.getItem('token') && !!user;

    if (isLoggedIn) renderNotifBell();

    const menuHtml = isLoggedIn ? `
        <div class="dots-menu">
            <button class="dots-btn" aria-label="Menu de opções" aria-expanded="false" aria-haspopup="true">⋮</button>
            <div class="dropdown-menu">
                <div class="dropdown-header">
                    <div class="dd-name">${escapeHtml(user.name || user.nome || '')}</div>
                    <div class="dd-email">${escapeHtml(user.email || '')}</div>
                </div>
                <a href="/pages/meu-perfil.html" class="dropdown-item">👤 Minha Conta</a>
                ${user.role === 'ROLE_ADMIN'
                    ? '<a href="/pages/admin.html" class="dropdown-item">🛡️ Painel Master Admin</a>'
                    : '<a href="/pages/dashboard.html" class="dropdown-item">📊 Meu Painel</a>'}
                ${user.role === 'Cliente' ? '<a href="/pages/minha-equipe.html" class="dropdown-item">❤️ Minha equipe</a>' : ''}
                <a href="/pages/configuracoes.html" class="dropdown-item">⚙️ Configurações</a>
                <a href="/pages/notificacoes.html" class="dropdown-item">🔔 Notificações</a>
                <a href="/pages/ajuda.html" class="dropdown-item">❓ Ajuda e Suporte</a>
                <a href="/pages/termos.html" class="dropdown-item">📄 Termos e Privacidade</a>
                <a href="#" class="dropdown-item danger" onclick="logout()">🚪 Sair</a>
            </div>
        </div>
    ` : `
        <div class="dots-menu">
            <button class="dots-btn" aria-label="Menu de opções" aria-expanded="false" aria-haspopup="true">⋮</button>
            <div class="dropdown-menu">
                <div class="dropdown-header">
                    <div class="dd-name">Bem-vindo</div>
                    <div class="dd-email">Faça login para acessar sua conta</div>
                </div>
                <a href="/pages/login.html" class="dropdown-item">🔑 Entrar</a>
                <a href="#" class="dropdown-item" id="criarContaBtn">📝 Criar Conta</a>
                <a href="/pages/configuracoes.html" class="dropdown-item">⚙️ Configurações</a>
                <a href="/pages/ajuda.html" class="dropdown-item">❓ Ajuda e Suporte</a>
                <a href="/pages/termos.html" class="dropdown-item">📄 Termos e Privacidade</a>
            </div>
        </div>
    `;

    nav.insertAdjacentHTML('beforeend', menuHtml);
    const dotsMenuEl = nav.lastElementChild;
    preencherMenuExplorar();

    if (!isLoggedIn) {
        const criarBtn = document.getElementById('criarContaBtn');
        criarBtn.addEventListener('click', (e) => {
            e.preventDefault();
            menu.classList.remove('open');
            btn.setAttribute('aria-expanded', 'false');
            showRoleModal();
        });
    }

    const btn = dotsMenuEl.querySelector('.dots-btn');
    const menu = dotsMenuEl.querySelector('.dropdown-menu');
    btn.addEventListener('click', (e) => {
        e.stopPropagation();
        const open = menu.classList.toggle('open');
        btn.setAttribute('aria-expanded', open);
    });
    document.addEventListener('click', (e) => {
        if (!menu.contains(e.target) && e.target !== btn) {
            menu.classList.remove('open');
            btn.setAttribute('aria-expanded', 'false');
        }
    });
}

function renderNotifBell() {
    const nav = document.querySelector('header nav');
    if (!nav) return;

    const bell = document.createElement('a');
    bell.className = 'notif-bell';
    bell.href = '/pages/notificacoes.html';
    bell.title = 'Notificações';
    bell.innerHTML = '🔔';
    const badge = document.createElement('span');
    badge.className = 'notif-badge';
    badge.style.display = 'none';
    bell.appendChild(badge);
    nav.insertBefore(bell, nav.firstChild);

    let ultimoTotal = 0;
    atualizarContador = async () => {
        let total;
        try {
            total = await apiRequest('/notificacoes/nao-lidas', { skipAuthRedirect: true });
            badge.textContent = total > 9 ? '9+' : total;
            badge.style.display = total > 0 ? 'inline-flex' : 'none';
        } catch (e) {
            bell.remove();
            if (e.message === 'Sessão expirada') sairSeSessaoCaiu();
            return;
        }
        try {
            conversasNovas = total > 0 ? await apiRequest('/notificacoes/conversas-novas', { skipAuthRedirect: true }) : 0;
            pintarNumeroDoChat();
        } catch (e) { /* fica o número anterior até a próxima consulta */ }
        if (total !== ultimoTotal && total > 0) mostrarAvisosDaAgenda().catch(() => { /* tenta de novo no próximo aviso */ });
        ultimoTotal = total;
    };

    atualizarContador();
    setInterval(atualizarContador, 30000);
}

// Sininho e número do Chat são consultados juntos; só existe para quem está logado (renderNotifBell)
let atualizarContador = async () => {};
// Voltar do navegador pode trazer a página da memória, com os números de antes
window.addEventListener('pageshow', e => { if (e.persisted) atualizarContador(); });

// Número no ícone do Chat (dock): conversas com mensagem nova, não o total de mensagens
let conversasNovas = 0;
function pintarNumeroDoChat() {
    const icone = document.querySelector('.dock a[href="/pages/chat.html"] i');
    if (!icone) return; // a dock ainda não foi montada: ela chama esta função quando ficar pronta
    let numero = icone.querySelector('.chat-numero');
    if (!conversasNovas) { numero?.remove(); return; }
    if (!numero) {
        numero = document.createElement('span');
        numero.className = 'notif-badge chat-numero';
        icone.appendChild(numero);
    }
    numero.textContent = conversasNovas > 99 ? '99+' : conversasNovas;
    numero.title = conversasNovas + (conversasNovas > 1 ? ' conversas novas' : ' conversa nova');
}

// Chamada pelo chat.html quando a conversa está aberta na tela: os avisos dela ficam lidos e o número diminui
async function marcarConversaLida(id) {
    try {
        await apiRequest('/notificacoes/conversas/' + encodeURIComponent(id) + '/lidas', { method: 'PUT', skipAuthRedirect: true });
        atualizarContador();
    } catch (e) { /* o número continua e a próxima abertura tenta de novo */ }
}

function showRoleModal() {
    if (document.getElementById('roleModal')) return;
    const modal = document.createElement('div');
    modal.id = 'roleModal';
    modal.style.cssText = 'position:fixed;top:0;left:0;right:0;bottom:0;background:rgba(0,0,0,0.5);z-index:3000;display:flex;align-items:center;justify-content:center';
    modal.innerHTML = `
        <div class="avaliar-card" style="max-width:380px;width:90%;text-align:center">
            <h3 style="color:var(--black);margin-bottom:6px">Criar Conta</h3>
            <p style="color:var(--gray-500);margin-bottom:24px;font-size:0.9rem">Como você quer usar o Offerdeman?</p>
            <a href="/pages/register.html" style="display:block;padding:16px;border:2px solid var(--gray-200);border-radius:14px;text-decoration:none;color:var(--black);margin-bottom:12px;transition:border-color 0.2s" onmouseover="this.style.borderColor='var(--primary)'" onmouseout="this.style.borderColor='var(--gray-200)'">
                <div style="font-size:1.5rem;margin-bottom:4px">🛒</div>
                <strong>Quero Contratar</strong>
                <div style="font-size:0.8rem;color:var(--gray-500);margin-top:2px">Encontre profissionais para seus serviços</div>
            </a>
            <a href="/pages/register.html?role=prestador" style="display:block;padding:16px;border:2px solid var(--gray-200);border-radius:14px;text-decoration:none;color:var(--black);transition:border-color 0.2s" onmouseover="this.style.borderColor='var(--success)'" onmouseout="this.style.borderColor='var(--gray-200)'">
                <div style="font-size:1.5rem;margin-bottom:4px">🛠️</div>
                <strong>Sou Profissional</strong>
                <div style="font-size:0.8rem;color:var(--gray-500);margin-top:2px">Divulgue seus serviços para clientes no DF</div>
            </a>
            <button onclick="this.closest('#roleModal').remove()" style="margin-top:16px;background:none;border:none;color:var(--gray-500);cursor:pointer;font-size:0.9rem">Cancelar</button>
        </div>
    `;
    modal.addEventListener('click', (e) => { if (e.target === modal) modal.remove(); });
    document.body.appendChild(modal);
}

// ── Avaliação do serviço ──
// Texto vindo de outros usuários (comentário, nome) precisa passar por aqui antes de entrar em innerHTML.
function escapeHtml(texto) {
    return String(texto == null ? '' : texto).replace(/[&<>"']/g, c =>
        ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}

const NOTAS_AVALIACAO = ['', 'Ruim', 'Regular', 'Bom', 'Muito bom', 'Excelente'];

function fecharModalAvaliacao() {
    const el = document.getElementById('avaliarModal');
    if (el) el.remove();
}

/**
 * Abre a janela "Como foi o serviço?" para um agendamento concluído (objeto de /agendamentos/me).
 * aoFinalizar(enviou) roda quando a janela fecha: true se a avaliação foi enviada, false se o cliente adiou.
 */
function abrirModalAvaliacao(agendamento, aoFinalizar) {
    fecharModalAvaliacao();
    let nota = 0;
    const partes = (agendamento.data || '').split('-');
    const dataTxt = partes.length === 3 ? partes[2] + '/' + partes[1] + '/' + partes[0] : '';

    const overlay = document.createElement('div');
    overlay.id = 'avaliarModal';
    overlay.className = 'avaliar-overlay';
    overlay.innerHTML = `
        <div class="avaliar-card" role="dialog" aria-modal="true" aria-labelledby="avaliarTitulo">
            <h3 id="avaliarTitulo">Como foi o serviço?</h3>
            <p class="avaliar-sub">${escapeHtml(agendamento.prestadorNome || 'Profissional')}${dataTxt ? ' · ' + dataTxt : ''}</p>
            <div class="avaliar-estrelas" role="radiogroup" aria-label="Nota de 1 a 5 estrelas">
                ${[1, 2, 3, 4, 5].map(n => `<button type="button" data-nota="${n}" role="radio" aria-checked="false" aria-label="${n} ${n === 1 ? 'estrela' : 'estrelas'}">★</button>`).join('')}
            </div>
            <div class="avaliar-nota-texto" id="avaliarNotaTexto"></div>
            <textarea id="avaliarComentario" maxlength="1000" placeholder="Quer contar como foi? (opcional)"></textarea>
            <div class="avaliar-erro" id="avaliarErro" role="alert"></div>
            <div class="avaliar-acoes">
                <button type="button" class="btn btn-primary" id="avaliarEnviar" disabled>Enviar avaliação</button>
                <button type="button" class="avaliar-pular" id="avaliarPular">Agora não</button>
            </div>
        </div>`;
    document.body.appendChild(overlay);

    const botoes = overlay.querySelectorAll('.avaliar-estrelas button');
    const enviar = overlay.querySelector('#avaliarEnviar');
    const erro = overlay.querySelector('#avaliarErro');

    function pintar(ate) {
        botoes.forEach(b => b.classList.toggle('ativa', Number(b.dataset.nota) <= ate));
    }
    botoes.forEach(b => {
        const n = Number(b.dataset.nota);
        b.addEventListener('mouseenter', () => pintar(n));
        b.addEventListener('focus', () => pintar(n));
        b.addEventListener('click', () => {
            nota = n;
            botoes.forEach(x => x.setAttribute('aria-checked', String(Number(x.dataset.nota) === nota)));
            overlay.querySelector('#avaliarNotaTexto').textContent = NOTAS_AVALIACAO[nota];
            enviar.disabled = false;
            pintar(nota);
        });
    });
    overlay.querySelector('.avaliar-estrelas').addEventListener('mouseleave', () => pintar(nota));

    function terminar(enviou) {
        fecharModalAvaliacao();
        if (aoFinalizar) aoFinalizar(enviou);
    }
    overlay.querySelector('#avaliarPular').addEventListener('click', () => terminar(false));
    overlay.addEventListener('click', (e) => { if (e.target === overlay) terminar(false); });

    enviar.addEventListener('click', async () => {
        erro.textContent = '';
        enviar.disabled = true;
        enviar.textContent = 'Enviando...';
        try {
            await apiRequest('/prestadores/' + agendamento.prestadorId + '/avaliacoes', {
                method: 'POST',
                body: JSON.stringify({
                    agendamentoId: agendamento.id,
                    rating: nota,
                    comment: overlay.querySelector('#avaliarComentario').value
                })
            });
            // Gostou (4 ou 5 estrelas) e ainda não salvou: oferece guardar o profissional na equipe
            let oferecerEquipe = false;
            if (nota >= 4 && ehClienteLogado()) {
                const ids = await carregarIdsEquipe();
                oferecerEquipe = !ids.has(agendamento.prestadorId);
            }
            const primeiroNome = (agendamento.prestadorNome || 'o profissional').trim().split(/\s+/)[0];
            overlay.querySelector('.avaliar-card').innerHTML = oferecerEquipe ? `
                <div style="font-size:2.4rem">❤️</div>
                <h3 style="margin:8px 0 4px">Obrigado pela avaliação!</h3>
                <p class="avaliar-sub">Salvar ${escapeHtml(primeiroNome)} na sua equipe? Assim fica fácil agendar de novo.</p>
                <div class="avaliar-erro" id="avaliarErroEquipe" role="alert"></div>
                <div class="avaliar-acoes">
                    <button type="button" class="btn btn-primary" id="avaliarSalvarEquipe">Salvar na minha equipe</button>
                    <button type="button" class="avaliar-pular" id="avaliarFechar">Agora não</button>
                </div>` : `
                <div style="font-size:2.4rem">🎉</div>
                <h3 style="margin:8px 0 4px">Obrigado pela avaliação!</h3>
                <p class="avaliar-sub">Ela ajuda outros clientes a escolher bem.</p>
                <div class="avaliar-acoes"><button type="button" class="btn btn-primary" id="avaliarFechar">Fechar</button></div>`;
            overlay.querySelector('#avaliarFechar').addEventListener('click', () => terminar(true));
            const salvarEquipe = overlay.querySelector('#avaliarSalvarEquipe');
            if (salvarEquipe) salvarEquipe.addEventListener('click', async () => {
                salvarEquipe.disabled = true;
                try {
                    await alternarEquipe(agendamento.prestadorId, true);
                    overlay.querySelector('.avaliar-card').innerHTML = `
                        <div style="font-size:2.4rem">✅</div>
                        <h3 style="margin:8px 0 4px">${escapeHtml(primeiroNome)} está na sua equipe</h3>
                        <p class="avaliar-sub">Veja e agende de novo em <a href="/pages/minha-equipe.html">Minha equipe</a>.</p>
                        <div class="avaliar-acoes"><button type="button" class="btn btn-primary" id="avaliarFechar">Fechar</button></div>`;
                    overlay.querySelector('#avaliarFechar').addEventListener('click', () => terminar(true));
                } catch (err) {
                    overlay.querySelector('#avaliarErroEquipe').textContent = err.message;
                    salvarEquipe.disabled = false;
                }
            });
        } catch (err) {
            erro.textContent = err.message;
            enviar.disabled = false;
            enviar.textContent = 'Enviar avaliação';
        }
    });

    botoes[0].focus();
}

// Na tela principal: se o cliente tem um serviço concluído sem avaliação, pede a nota (como o app da Uber).
// "Agora não" esconde o pedido só nesta sessão do navegador; o botão "Avaliar" em Agendamentos continua lá.
async function verificarAvaliacoesPendentes() {
    if (!localStorage.getItem('token') || document.getElementById('avaliarModal')) return;
    let dispensados = [];
    try { dispensados = JSON.parse(sessionStorage.getItem('avaliacoesDispensadas') || '[]'); } catch (e) {}
    try {
        const pendentes = await apiRequest('/agendamentos/avaliacoes-pendentes', { skipAuthRedirect: true });
        const proximo = pendentes.find(a => !dispensados.includes(a.id));
        if (!proximo) return;
        abrirModalAvaliacao(proximo, (enviou) => {
            if (!enviou) {
                dispensados.push(proximo.id);
                try { sessionStorage.setItem('avaliacoesDispensadas', JSON.stringify(dispensados)); } catch (e) {}
            }
            verificarAvaliacoesPendentes();
        });
    } catch (e) { /* sem sessão ou sem rede: simplesmente não mostra o pedido */ }
}

// ── Preço de referência do prestador ──
// Texto "A partir de R$ 180/diária" que o servidor monta (precoResumo) para os cartões; '' se não informou.
function precoRefHtml(p) {
    return p && p.precoResumo ? '<div class="preco-ref">' + escapeHtml(p.precoResumo) + '</div>' : '';
}

// "Compareceu a 18 de 19 serviços": histórico de comparecimento (informação, não punição).
// Devolve '' enquanto não há nenhum serviço registrado.
function comparecimentoTexto(comparecidos, registrados) {
    if (!registrados) return '';
    return 'Compareceu a ' + comparecidos + ' de ' + registrados + (registrados === 1 ? ' serviço' : ' serviços');
}

// ── Avaliação justa de tempo de resposta (mesma metodologia do backend: RespostaService) ──
// Usa mediana em horário comercial (08h–20h), janela de 90 dias, taxa de resposta e amostra mínima.
function formatarTempoRespostaJusto(min) {
    if (min == null) return '';
    if (min <= 1) return '1 min';
    if (min < 60) return min + ' min';
    const h = Math.round(min / 60);
    return h + 'h';
}

function respostaBadgeHtml(p, detalhado = false) {
    if (!p) return '';
    const min = p.tempoMedioRespostaMinutos;
    const taxa = p.taxaRespostaPercentual;
    const total = p.totalRespostasAvaliadas || 0;
    const nivel = p.nivelResposta;

    if (!nivel && min == null) return '';

    const tempoTxt = formatarTempoRespostaJusto(min);
    const dicaPartes = [];
    if (tempoTxt) dicaPartes.push('Mediana de ~' + tempoTxt + ' em horário comercial (8h–20h)');
    if (taxa != null) dicaPartes.push(taxa + '% das mensagens respondidas');
    if (total > 0) dicaPartes.push('baseado em ' + total + (total === 1 ? ' resposta' : ' respostas') + ' nos últimos 90 dias');
    const dica = escapeHtml(dicaPartes.join(' · '));

    let badge = '';
    if (nivel === 'MUITO_RAPIDO') {
        badge = '<span class="selo-rapido" title="' + dica + '">⚡ Responde rápido' + (tempoTxt ? ' · ~' + escapeHtml(tempoTxt) : '') + '</span>';
    } else if (nivel === 'RAPIDO') {
        badge = '<span class="selo-rapido selo-rapido-bom" title="' + dica + '">⚡ Responde em ~' + escapeHtml(tempoTxt) + '</span>';
    } else if (nivel === 'LENTO') {
        const label = tempoTxt ? '⏱️ ~' + escapeHtml(tempoTxt) + ' para responder'
            : (taxa != null ? '⏱️ Responde ' + taxa + '% das mensagens' : '');
        if (label) badge = '<span class="selo-resposta-lento" title="' + dica + '">' + label + '</span>';
    } else if (tempoTxt) {
        badge = '<span class="selo-resposta-neutro" title="' + dica + '">💬 Costuma responder em ~' + escapeHtml(tempoTxt) + '</span>';
    }

    if (!badge) return '';
    let html = '<div class="resposta-wrap">' + badge + '</div>';
    if (detalhado && (taxa != null || total > 0)) {
        const resumo = [];
        if (taxa != null) resumo.push('Taxa de resposta: <strong>' + taxa + '%</strong>');
        if (total > 0) resumo.push(total + (total === 1 ? ' resposta avaliada' : ' respostas avaliadas') + ' (últimos 90 dias, 8h–20h)');
        html += '<div class="resposta-detalhe">' + resumo.join(' · ') + '</div>';
    }
    return html;
}

// ── Nível do prestador (Bronze / Prata / Ouro / Diamante exclusivo da plataforma com Verificado) ──
function nivelBadgeHtml(p) {
    if (!p || !p.nivel) return '';
    const codigo = String(p.nivel).toUpperCase();
    const icone = p.nivelIcone || ({ DIAMANTE: '💎', OURO: '🥇', PRATA: '🥈', BRONZE: '🥉' }[codigo] || '🥉');
    const label = p.nivelLabel || codigo;
    return '<span class="nivel-badge nivel-' + escapeHtml(codigo.toLowerCase()) + '" title="Nível ' + escapeHtml(label) + '">'
        + escapeHtml(icone) + ' Nível ' + escapeHtml(label) + '</span>';
}

function saudacaoLocal() {
    const h = new Date().getHours();
    if (h >= 5 && h < 12) return 'Bom dia';
    if (h >= 12 && h < 18) return 'Boa tarde';
    return 'Boa noite';
}

// Monta no container os campos do preço (valor, como cobra e observação). As unidades vêm de GET /api/unidades-preco.
// "prestador" traz o preço já salvo (ou null). Use lerCampoPreco(container) para pegar o que foi digitado.
async function montarCampoPreco(container, prestador) {
    let unidades = [];
    try { unidades = await apiRequest('/unidades-preco', { skipAuthRedirect: true }); } catch (e) { /* segue sem as opções */ }
    container.innerHTML = `
        <p style="color:var(--gray-500);font-size:0.85rem;margin-bottom:8px">Mostra "A partir de R$ ..." no seu cartão e deixa o cliente comparar preços. O valor final é sempre combinado entre você e o cliente.</p>
        <div class="preco-linha">
            <input type="text" class="preco-valor" inputmode="decimal" maxlength="10" placeholder="Valor em R$ (ex.: 180)" aria-label="Valor do preço de referência em reais">
            <select class="preco-unidade" aria-label="Como você cobra">
                <option value="">Como você cobra?</option>
                ${unidades.map(u => '<option value="' + escapeHtml(u.value) + '">' + escapeHtml(u.label) + '</option>').join('')}
            </select>
        </div>
        <input type="text" class="preco-obs" maxlength="200" placeholder="Observação (opcional). Ex.: material de limpeza por conta do cliente" aria-label="Observação sobre o preço" style="margin-top:8px">`;
    if (prestador && prestador.precoBase != null) {
        container.querySelector('.preco-valor').value = String(prestador.precoBase).replace('.', ',').replace(/,00$/, '');
        container.querySelector('.preco-unidade').value = prestador.unidadePreco || '';
        container.querySelector('.preco-obs').value = prestador.observacaoPreco || '';
    }
}

// Lê os campos de montarCampoPreco no formato que a API espera. Tudo vazio = sem preço (apaga o que existia).
// Lança Error com a mensagem para o usuário se estiver incompleto ou inválido.
function lerCampoPreco(container) {
    const texto = container.querySelector('.preco-valor').value.replace(/R\$|\s/g, '');
    const unidade = container.querySelector('.preco-unidade').value;
    const obs = container.querySelector('.preco-obs').value.trim();

    if (!texto && !unidade) return { precoBase: null, unidadePreco: '', observacaoPreco: '' };
    if (!texto) throw new Error('Informe o valor do preço de referência ou deixe "Como você cobra?" em branco');

    // aceita "180", "180,50" e "1.200,50"
    const numero = Number(texto.includes(',') ? texto.replace(/\./g, '').replace(',', '.') : texto);
    if (!isFinite(numero) || numero <= 0) throw new Error('O preço de referência deve ser um valor maior que zero');
    if (numero > 100000) throw new Error('O preço de referência deve ser de no máximo R$ 100.000');
    if (!unidade) throw new Error('Escolha como você cobra o preço (por hora, por diária, por visita ou por serviço)');
    return { precoBase: Math.round(numero * 100) / 100, unidadePreco: unidade, observacaoPreco: obs };
}

/* Liquid glass: barra inferior e atalhos de login/cadastro */
document.addEventListener('DOMContentLoaded', () => {
    const pagina = location.pathname.split('/').pop() || 'index.html';
    const logado = !!localStorage.getItem('token');
    if (pagina !== 'video.html') {
        const u = usuarioAtual();
        const ehAdmin = logado && u.role === 'ROLE_ADMIN';
        const ehPro = logado && u.role === 'Prestador de Serviço';
        let itens;
        if (!logado) {
            itens = [['/', 'index.html', '🏠', 'Início'], ['/pages/explorar.html', 'explorar.html', '🔎', 'Buscar'], ['/pages/login.html', 'login.html', '👤', 'Entrar']];
        } else if (ehAdmin) {
            itens = [['/', 'index.html', '🏠', 'Início'], ['/pages/admin.html', 'admin.html', '🛡️', 'Master'], ['/pages/explorar.html', 'explorar.html', '🔎', 'Buscar'], ['/pages/meu-perfil.html', 'meu-perfil.html', '👤', 'Conta']];
        } else if (ehPro) {
            itens = [['/', 'index.html', '🏠', 'Início'], ['/pages/dashboard.html', 'dashboard.html', '📊', 'Painel'], ['/pages/agendamentos.html', 'agendamentos.html', '📅', 'Agenda'], ['/pages/disponibilidade.html', 'disponibilidade.html', '🕒', 'Horários'], ['/pages/chat.html', 'chat.html', '💬', 'Chat'], ['/pages/meu-perfil.html', 'meu-perfil.html', '👤', 'Conta']];
        } else {
            itens = [['/', 'index.html', '🏠', 'Início'], ['/pages/dashboard.html', 'dashboard.html', '📊', 'Painel'], ['/pages/explorar.html', 'explorar.html', '🔎', 'Buscar'], ['/pages/agendamentos.html', 'agendamentos.html', '📅', 'Agenda'], ['/pages/chat.html', 'chat.html', '💬', 'Chat'], ['/pages/meu-perfil.html', 'meu-perfil.html', '👤', 'Conta']];
        }
        const nav = document.createElement('nav');
        nav.className = 'dock';
        nav.innerHTML = itens.map(([h, p, i, t]) => `<a href="${h}"${p === pagina ? ' aria-current="page"' : ''}><i>${i}</i>${t}</a>`).join('');
        document.body.appendChild(nav);
        pintarNumeroDoChat();
    }
    const senha = document.getElementById('password');
    if (senha) {
        const ver = document.createElement('button');
        ver.type = 'button'; ver.className = 'btn'; ver.textContent = 'Mostrar senha';
        ver.onclick = () => { const o = senha.type === 'password'; senha.type = o ? 'text' : 'password'; ver.textContent = o ? 'Ocultar senha' : 'Mostrar senha'; };
        senha.after(ver);
        senha.autocomplete = pagina === 'login.html' ? 'current-password' : 'new-password';
        document.getElementById('email').autocomplete = 'email';
    }
    const cadastro = document.getElementById('registerForm');
    if (cadastro) {
        const q = new URLSearchParams(location.search), pro = q.get('role') === 'prestador';
        const link = (papel) => { const n = new URLSearchParams(q); n.set('role', papel); return '?' + n.toString().replace(/&/g, '&amp;'); };
        cadastro.insertAdjacentHTML('afterbegin', `<div class="papel"><a href="${link('consumidor')}"${pro ? '' : ' aria-current="true"'}>Quero contratar</a><a href="${link('prestador')}"${pro ? ' aria-current="true"' : ''}>Quero trabalhar</a></div>`);
    }
    // Completar cadastro: o que não é obrigatório fica recolhido
    const completar = document.getElementById('completarForm');
    if (completar) {
        const extra = document.createElement('details');
        extra.className = 'opcional';
        extra.innerHTML = '<summary>Adicionar foto, endereço, descrição (opcional)</summary>';
        const grupos = new Set(['photoInput', 'cep', 'logradouro', 'descricao']
            .map(id => document.getElementById(id)?.closest('#completarForm > *')).filter(g => g && !g.querySelector('[required]')));
        grupos.forEach(g => extra.appendChild(g));
        if (grupos.size) completar.querySelector('[type=submit]')?.before(extra);
    }
});

/* v4: avatares no chat e agenda rápida */
document.addEventListener('DOMContentLoaded', () => {
    const pro = (JSON.parse(localStorage.getItem('user') || 'null') || {}).role === 'Prestador de Serviço';

    const lista = document.getElementById('conversasList');
    if (lista) {
        const fotos = {};
        new MutationObserver(() => lista.querySelectorAll('.chat-sidebar-item').forEach(item => {
            if (item.querySelector('.chat-avatar')) return;
            const av = document.createElement('span');
            av.className = 'chat-avatar';
            av.textContent = (item.querySelector('strong')?.textContent || '?').split(' ').map(n => n[0]).slice(0, 2).join('');
            item.prepend(av);
            const eu = usuarioAtual();
            const c = typeof conversas !== 'undefined' && conversas.find(x => String(x.id) === item.dataset.conversaId && x.clienteId === eu.id);
            if (!c) return;
            fotos[c.prestadorId] ||= apiRequest('/prestadores/' + c.prestadorId).catch(() => null);
            fotos[c.prestadorId].then(p => {
                if (p?.fotoPerfil) { av.textContent = ''; av.style.backgroundImage = `url("${encodeURI(p.fotoPerfil)}")`; }
            });
        })).observe(lista, { childList: true, subtree: true });
    }

    const antigo = document.getElementById('diasContainer');
    if (antigo) montarAgendaRapida(antigo.closest('.card'));
});

async function montarAgendaRapida(cardAntigo) {
    let atual;
    try { atual = await apiRequest('/prestadores/me/disponibilidade'); } catch (e) { return; }
    const turnos = [['Manhã', '08:00', '12:00'], ['Tarde', '13:00', '18:00'], ['Noite', '18:00', '22:00']];
    // diaSemana segue o que a tela antiga usa: 1 = segunda ... 7 = domingo
    const dias = ['Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb', 'Dom'];
    const card = document.createElement('div');
    card.className = 'card';
    card.innerHTML = '<h2>Quando você atende?</h2><p>Toque nos turnos. Salvar substitui os horários atuais.</p><div class="semana"><span></span>' +
        turnos.map(t => `<span>${t[0]}<br><small>${t[1].slice(0, 2)}–${t[2].slice(0, 2)}h</small></span>`).join('') +
        dias.map((d, i) => `<span>${d}</span>` + turnos.map((t, j) => {
            const on = atual.some(a => a.diaSemana === i + 1 && a.horaInicio.slice(0, 5) <= t[1] && a.horaFim.slice(0, 5) >= t[2]);
            return `<button type="button" class="slot" data-d="${i + 1}" data-t="${j}" aria-pressed="${on}" aria-label="${d} ${t[0]}">✓</button>`;
        }).join('')).join('') +
        '</div><button type="button" class="btn btn-outline" data-uteis>Seg a sex, manhã e tarde</button> <button type="button" class="btn btn-primary" data-salvar>Salvar agenda</button>';
    const fino = document.createElement('details');
    fino.innerHTML = '<summary style="cursor:pointer;padding:16px;font-weight:700">Ajustar horários exatos</summary>';
    cardAntigo.before(card, fino);
    fino.appendChild(cardAntigo);
    const exato = atual.every(a => turnos.some(t => a.horaInicio.slice(0, 5) === t[1]) && turnos.some(t => a.horaFim.slice(0, 5) === t[2]));
    card.addEventListener('click', async (e) => {
        const b = e.target.closest('button');
        if (!b) return;
        if (b.classList.contains('slot')) b.setAttribute('aria-pressed', b.getAttribute('aria-pressed') !== 'true');
        if ('uteis' in b.dataset) card.querySelectorAll('.slot').forEach(s => s.setAttribute('aria-pressed', s.dataset.d <= 5 && s.dataset.t < 2));
        if (!('salvar' in b.dataset)) return;
        const faixas = [];
        card.querySelectorAll('.slot[aria-pressed=true]').forEach(s => {
            const t = turnos[s.dataset.t], dia = Number(s.dataset.d), ult = faixas[faixas.length - 1];
            if (ult && ult.diaSemana === dia && ult.horaFim === t[1] + ':00') ult.horaFim = t[2] + ':00';
            else faixas.push({ diaSemana: dia, horaInicio: t[1] + ':00', horaFim: t[2] + ':00' });
        });
        if (!faixas.length && !await confirmar(AVISO_SEM_HORARIOS, { titulo: 'Salvar sem horários?', sim: 'Salvar mesmo assim', perigo: true })) return;
        if (!exato && !await confirmar('Você tem horários personalizados. Eles serão trocados pelos turnos marcados.', { titulo: 'Substituir seus horários?', sim: 'Substituir' })) return;
        b.disabled = true;
        try { await apiRequest('/prestadores/me/disponibilidade', { method: 'PUT', body: JSON.stringify(faixas) }); location.reload(); }
        catch (err) { avisar(err.message); b.disabled = false; }
    });
}

/* Auditoria: páginas privadas exigem login e voltam ao destino depois */
// configuracoes fica aberta: o visitante pode trocar o tema (a página esconde as partes da conta)
const PAGINA_PRIVADA = ['admin', 'agendamentos', 'chat', 'dashboard', 'minha-equipe', 'meu-perfil', 'meus-dispositivos', 'disponibilidade', 'completar-perfil', 'notificacoes', 'propostas', 'video']
    .includes(location.pathname.split('/').pop().replace('.html', ''));

function irParaLogin() {
    location.replace('/pages/login.html?redirect=' + encodeURIComponent(location.pathname + location.search));
}
if (PAGINA_PRIVADA && !(localStorage.getItem('token') && localStorage.getItem('user'))) irParaLogin();

// A sessão foi encerrada em outro aparelho (ou venceu) com a página aberta: não deixa os dados da conta na tela
async function sairSeSessaoCaiu() {
    if (await sincronizarConta() || !PAGINA_PRIVADA) return;
    popupNaProximaPagina('Você saiu da conta', 'Sua sessão neste aparelho foi encerrada. Entre de novo para continuar.', { tipo: 'erro' });
    irParaLogin();
}

/* Auditoria: encerrar chamada de vídeo (a rota existia no backend, sem botão) */
document.addEventListener('DOMContentLoaded', () => {
    const sala = new URLSearchParams(location.search).get('room');
    const topo = document.querySelector('.video-header');
    if (!sala || !topo || !localStorage.getItem('token')) return;
    const b = document.createElement('button');
    b.className = 'btn btn-danger'; b.textContent = 'Encerrar chamada';
    b.onclick = async () => {
        if (!await confirmar('A chamada termina para os dois.', { titulo: 'Encerrar a chamada?', sim: 'Encerrar', perigo: true })) return;
        try { await apiRequest('/video-calls/' + encodeURIComponent(sala) + '/encerrar', { method: 'PUT' }); history.back(); }
        catch (e) { avisar(e.message); }
    };
    topo.appendChild(b);
});

/* ===== V5: marca, seletor de horário e agenda automática ===== */
document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('.logo').forEach(l => l.innerHTML = '<img src="/css/logo.png" alt=""><b><span>Offer</span>Deman</b>');
    document.head.insertAdjacentHTML('beforeend', '<link rel="icon" href="/css/logo.png">');
});

/* Seletor de horário: o campo inteiro abre; roda do mouse, arrastar, setas ou clique */
function abrirRelogio(campo) {
    if (document.querySelector('.relogio')) return;
    const [h, m] = (campo.value || '08:00').split(':').map(Number);
    const mins = [...new Set([...Array.from({ length: 12 }, (_, i) => i * 5), m])].sort((a, b) => a - b);
    const cols = [{ v: [...Array(24).keys()], i: h }, { v: mins, i: mins.indexOf(m) }];
    const fundo = document.createElement('div');
    fundo.className = 'relogio';
    fundo.innerHTML = '<div role="dialog" aria-label="Escolher horário"><h3>Escolha o horário</h3><div class="rodas"><div class="roda" tabindex="0"></div><b>:</b><div class="roda" tabindex="0"></div></div><button type="button" class="btn btn-primary" data-ok>Confirmar</button> <button type="button" class="btn btn-outline" data-x>Cancelar</button></div>';
    document.body.appendChild(fundo);
    const dois = n => String(n).padStart(2, '0');
    fundo.querySelectorAll('.roda').forEach((el, k) => {
        const c = cols[k];
        const pintar = () => el.innerHTML = '<span data-p="-1">▲</span>' + [-2, -1, 0, 1, 2].map(p => `<span data-p="${p}"${p ? '' : ' class="sel"'}>${dois(c.v[(c.i + p + c.v.length) % c.v.length])}</span>`).join('') + '<span data-p="1">▼</span>';
        const andar = p => { c.i = (c.i + p + c.v.length) % c.v.length; pintar(); };
        let soma = 0, y = null, arrastou = false;
        el.onwheel = e => { e.preventDefault(); soma += e.deltaMode ? e.deltaY * 40 : e.deltaY; if (Math.abs(soma) >= 40) { andar(Math.sign(soma)); soma = 0; } };
        el.onpointerdown = e => { y = e.clientY; arrastou = false; };
        el.onpointermove = e => { if (y !== null && e.buttons && Math.abs(e.clientY - y) > 24) { andar(e.clientY < y ? 1 : -1); y = e.clientY; arrastou = true; } };
        el.onpointerup = e => { const p = e.target.dataset.p; if (!arrastou && p) andar(Number(p)); y = null; };
        el.onkeydown = e => { if (e.key === 'ArrowUp' || e.key === 'ArrowDown') { e.preventDefault(); andar(e.key === 'ArrowUp' ? -1 : 1); } };
        pintar();
    });
    fundo.onclick = e => {
        if ('ok' in e.target.dataset) {
            campo.value = cols.map(c => dois(c.v[c.i])).join(':');
            ['input', 'change'].forEach(t => campo.dispatchEvent(new Event(t, { bubbles: true })));
        }
        if (e.target === fundo || 'ok' in e.target.dataset || 'x' in e.target.dataset) fundo.remove();
    };
}
['pointerdown', 'mousedown', 'click', 'keydown'].forEach(tipo => document.addEventListener(tipo, e => {
    const c = e.target;
    if (c.matches?.('input[type=date]') && tipo === 'click') { try { c.showPicker(); } catch (_) {} return; }
    if (!c.matches?.('input[type=time]') || (tipo === 'keydown' && !['Enter', ' '].includes(e.key))) return;
    c.readOnly = true;
    e.preventDefault();
    if (tipo === 'click' || tipo === 'keydown') abrirRelogio(c);
}, true));

function usuarioAtual() { return JSON.parse(localStorage.getItem('user') || 'null') || {}; }
/* Agenda automática do profissional (substituiu o bloco de notas manual).
   O servidor cria os avisos: serviço agendado, lembrete da véspera e "Hora de sair" 1 h antes
   (AgendamentoLembreteService). Aqui eles só aparecem na tela, uma vez cada um neste navegador. */
const POPUP_AVISO_MS = 10000;

function chaveAvisosVistos() { return 'od-avisos-vistos-' + usuarioAtual().id; }

async function mostrarAvisosDaAgenda() {
    const naoLidos = (await apiRequest('/notificacoes', { skipAuthRedirect: true }))
        .filter(n => !n.lida && n.tipo === 'AGENDAMENTO'); // o mais novo vem primeiro
    let vistos = [];
    try { vistos = JSON.parse(localStorage.getItem(chaveAvisosVistos())) || []; } catch (e) { /* recomeça a lista */ }
    const novos = naoLidos.filter(n => !vistos.includes(n.id));
    if (!novos.length) return;
    localStorage.setItem(chaveAvisosVistos(), JSON.stringify(naoLidos.map(n => n.id)));
    document.dispatchEvent(new Event('agenda-mudou'));
    if (location.pathname.endsWith('notificacoes.html')) return; // a pessoa já está lendo a lista

    // "Hora de sair" passa na frente e fica na tela até a pessoa fechar
    const sair = novos.find(n => n.mensagem.startsWith('Hora de sair: '));
    const aviso = sair || novos[0];
    const [, prefixo] = aviso.mensagem.match(/^(Hora de sair: |Novo serviço agendado: |Serviço agendado! )/) || [];
    const titulo = prefixo ? prefixo.replace(/: $/, '').trim() : 'Aviso da sua agenda';
    const texto = aviso.mensagem.slice((prefixo || '').length)
        + (novos.length > 1 ? ' (e mais ' + (novos.length - 1) + (novos.length > 2 ? ' avisos' : ' aviso') + ' no sininho)' : '');
    mostrarPopupQuandoLivre(titulo, texto, {
        icone: '🔔', duracao: sair ? Infinity : POPUP_AVISO_MS,
        link: location.pathname.endsWith('agendamentos.html') ? null : '/pages/agendamentos.html', linkTexto: 'Ver na agenda'
    });
    if (sair) navigator.vibrate?.(300);
    try { if (window.Notification?.permission === 'granted') new Notification('OfferDeman', { body: aviso.mensagem, icon: '/css/logo.png' }); } catch (e) { /* o Android só aceita por service worker */ }
}

// Arquivo de calendário (.ics) de um serviço de /agendamentos/me, com alarme na véspera e 1 h antes
function baixarAlarme(a) {
    const limpo = s => String(s || '').replace(/[\\;,]/g, '\\$&').replace(/\r?\n/g, ' ');
    const quando = hora => a.data.replace(/-/g, '') + 'T' + hora.slice(0, 5).replace(':', '') + '00';
    const alarme = (t, texto) => ['BEGIN:VALARM', 'ACTION:DISPLAY', 'TRIGGER:' + t, 'DESCRIPTION:' + texto, 'END:VALARM'];
    const ics = ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//OfferDeman//PT', 'BEGIN:VEVENT', 'UID:' + a.id + '@offerdeman',
        'DTSTAMP:' + new Date().toISOString().replace(/[-:]|\.\d+/g, ''), 'DTSTART:' + quando(a.horaInicio), 'DURATION:PT1H',
        'SUMMARY:' + limpo((a.servico || 'Serviço') + ' - ' + a.clienteNome), 'LOCATION:' + limpo(a.clienteRegiao),
        ...alarme('-P1D', 'Serviço amanhã'), ...alarme('-PT60M', 'Hora de sair'), 'END:VEVENT', 'END:VCALENDAR'].join('\r\n');
    const link = document.createElement('a');
    link.href = URL.createObjectURL(new Blob([ics], { type: 'text/calendar' }));
    link.download = 'servico.ics';
    link.click();
}

/* Configurações: versão e data da última atualização (mude só aqui a cada versão) */
const VERSAO_SITE = { numero: '0.13', modificadoEm: '31/12/2026 às 14:06' };
document.addEventListener('DOMContentLoaded', () => {
    if (!location.pathname.endsWith('configuracoes.html')) return;
    document.querySelector('.container')?.insertAdjacentHTML('beforeend',
        '<div class="card" style="margin-top:20px"><h2>Atualização</h2>' +
        '<p>Versão ' + VERSAO_SITE.numero + '</p>' +
        '<p>Modificado em ' + VERSAO_SITE.modificadoEm + ' (horário de Brasília)</p></div>');
});

/* ===== Minha equipe: coração "Salvar na minha equipe" ===== */
// Regras: só clientes salvam; o prestador não vê o coração; no próprio perfil ele não aparece;
// o visitante que toca no coração vai para o login e volta para a mesma página.
function ehClienteLogado() {
    return !!localStorage.getItem('token') && usuarioAtual().role === 'Cliente';
}

let equipeIdsCache = null;
function carregarIdsEquipe() {
    if (!ehClienteLogado()) return Promise.resolve(new Set());
    if (!equipeIdsCache) {
        equipeIdsCache = apiRequest('/equipe/ids', { skipAuthRedirect: true })
            .then(ids => new Set(ids))
            .catch(() => { equipeIdsCache = null; return new Set(); });
    }
    return equipeIdsCache;
}

// HTML do coração para um prestador (objeto com id e usuarioId). comTexto = botão grande do perfil.
function coracaoEquipeHtml(p, comTexto) {
    const u = usuarioAtual();
    const logado = !!localStorage.getItem('token');
    if (!p || (logado && u.role !== 'Cliente') || (u.id && u.id === p.usuarioId)) return '';
    return '<button type="button" class="coracao-equipe' + (comTexto ? ' com-texto' : '') + '" data-equipe="' + escapeHtml(p.id)
        + '" aria-pressed="false" aria-label="Salvar na minha equipe" title="Salvar na minha equipe">'
        + '<span class="coracao-icone">♡</span>' + (comTexto ? '<span class="coracao-texto">Salvar na minha equipe</span>' : '') + '</button>';
}

function pintarCoracao(btn, salvo) {
    btn.setAttribute('aria-pressed', String(salvo));
    const rotulo = salvo ? 'Remover da minha equipe' : 'Salvar na minha equipe';
    btn.setAttribute('aria-label', rotulo);
    btn.title = rotulo;
    const icone = btn.querySelector('.coracao-icone');
    if (icone) icone.textContent = salvo ? '♥' : '♡';
    const texto = btn.querySelector('.coracao-texto');
    if (texto) texto.textContent = salvo ? 'Na minha equipe' : 'Salvar na minha equipe';
}

// Pinta os corações já desenhados na página conforme a equipe do cliente. Chamar depois de montar os cartões.
async function marcarCoracoesEquipe() {
    const ids = await carregarIdsEquipe();
    document.querySelectorAll('[data-equipe]').forEach(b => pintarCoracao(b, ids.has(b.dataset.equipe)));
}

async function alternarEquipe(prestadorId, salvar) {
    await apiRequest('/equipe/' + encodeURIComponent(prestadorId), { method: salvar ? 'PUT' : 'DELETE' });
    const ids = await carregarIdsEquipe();
    if (salvar) ids.add(prestadorId); else ids.delete(prestadorId);
    document.querySelectorAll('[data-equipe="' + CSS.escape(prestadorId) + '"]').forEach(b => pintarCoracao(b, salvar));
    // a página "Minha equipe" escuta para tirar o cartão de quem foi removido
    document.dispatchEvent(new CustomEvent('equipe-alterada', { detail: { prestadorId, salvo: salvar } }));
}

// Clique no coração (fase de captura: não deixa o clique abrir o cartão que está por baixo)
document.addEventListener('click', async (e) => {
    const btn = e.target.closest && e.target.closest('[data-equipe]');
    if (!btn) return;
    e.preventDefault();
    e.stopPropagation();
    if (!localStorage.getItem('token')) {
        location.href = '/pages/login.html?redirect=' + encodeURIComponent(location.pathname + location.search);
        return;
    }
    const salvar = btn.getAttribute('aria-pressed') !== 'true';
    btn.disabled = true;
    try { await alternarEquipe(btn.dataset.equipe, salvar); }
    catch (err) { avisar(err.message); }
    finally { btn.disabled = false; }
}, true);

/* ===== Popup temporário de confirmação (some sozinho em 5 s) =====
   mostrarPopup('Conta criada!', 'Agora complete seu perfil.')          -> aparece agora
   popupNaProximaPagina('Conta criada!', '...')                          -> aparece na página para onde o site vai em seguida
   Texto sempre via textContent (nunca innerHTML): pode conter o nome que a pessoa digitou. */
const POPUP_DURACAO_MS = 5000;

function mostrarPopup(titulo, mensagem, opcoes = {}) {
    const tipo = opcoes.tipo === 'erro' ? 'erro' : 'sucesso';
    const duracao = opcoes.duracao || POPUP_DURACAO_MS;
    const temTempo = isFinite(duracao); // Infinity = fica até a pessoa fechar
    document.querySelector('.popup-aviso')?.remove(); // um de cada vez

    const caixa = document.createElement('div');
    caixa.className = 'popup-aviso popup-' + tipo;
    caixa.setAttribute('role', tipo === 'erro' ? 'alert' : 'status');
    caixa.setAttribute('aria-live', tipo === 'erro' ? 'assertive' : 'polite');
    caixa.style.setProperty('--popup-duracao', duracao + 'ms');

    const icone = document.createElement('span');
    icone.className = 'popup-icone';
    icone.setAttribute('aria-hidden', 'true');
    icone.textContent = opcoes.icone || (tipo === 'erro' ? '!' : '✓');

    const textos = document.createElement('div');
    textos.className = 'popup-textos';
    const t = document.createElement('strong');
    t.textContent = titulo;
    textos.appendChild(t);
    if (mensagem) {
        const m = document.createElement('p');
        m.textContent = mensagem;
        textos.appendChild(m);
    }
    if (opcoes.link) {
        const l = document.createElement('a');
        l.className = 'popup-link';
        l.href = opcoes.link;
        l.textContent = opcoes.linkTexto || 'Abrir';
        textos.appendChild(l);
    }

    const fechar = document.createElement('button');
    fechar.type = 'button';
    fechar.className = 'popup-fechar';
    fechar.setAttribute('aria-label', 'Fechar aviso');
    fechar.textContent = '×';

    const barra = document.createElement('span');
    barra.className = 'popup-barra';
    barra.setAttribute('aria-hidden', 'true');

    caixa.append(icone, textos, fechar);
    if (temTempo) caixa.append(barra);
    document.body.appendChild(caixa);

    // O tempo corre sempre: passar o mouse ou o dedo em cima não pausa
    const sair = () => {
        caixa.classList.add('saindo');
        setTimeout(() => caixa.remove(), 250);
    };
    const timer = temTempo ? setTimeout(sair, duracao) : null;
    fechar.addEventListener('click', () => { clearTimeout(timer); sair(); });
    return caixa;
}

// Para avisos que chegam sozinhos: espera o popup atual ("Conta criada!"...) terminar em vez de tomar o lugar dele
function mostrarPopupQuandoLivre(...args) {
    if (document.querySelector('.popup-aviso')) setTimeout(() => mostrarPopupQuandoLivre(...args), 500);
    else mostrarPopup(...args);
}

// No lugar do alert() do navegador: textos longos ficam mais tempo na tela
function avisar(mensagem) {
    mostrarPopup('Atenção', mensagem, { tipo: 'erro', duracao: Math.max(POPUP_DURACAO_MS, String(mensagem).length * 70) });
}

/* ===== Pergunta de confirmação dentro do site (no lugar do confirm() do navegador) =====
   if (!await confirmar('Excluir esta conversa?', { sim: 'Excluir', perigo: true })) return;
   opcoes: titulo, detalhes ([['Dia', '24/12'], ...]), sim, nao, perigo. Devolve true só se a pessoa tocar no "sim";
   Esc, tocar fora e o outro botão devolvem false. Texto sempre via textContent. */
function confirmar(mensagem, opcoes = {}) {
    return new Promise(resolver => {
        const antes = document.activeElement;
        const fundo = document.createElement('div');
        fundo.className = 'avaliar-overlay confirmar-overlay';
        fundo.innerHTML = '<div class="avaliar-card" role="alertdialog" aria-modal="true" aria-labelledby="confirmarTitulo" aria-describedby="confirmarTexto">'
            + '<h3 id="confirmarTitulo"></h3><p class="avaliar-sub" id="confirmarTexto"></p><dl class="confirmar-detalhes"></dl>'
            + '<div class="confirmar-acoes"><button type="button" class="btn btn-outline" data-nao></button><button type="button" class="btn" data-sim></button></div></div>';
        fundo.querySelector('h3').textContent = opcoes.titulo || 'Confirmar';
        fundo.querySelector('p').textContent = mensagem;
        const dl = fundo.querySelector('dl');
        (opcoes.detalhes || []).forEach(([nome, valor]) => {
            const dt = document.createElement('dt'), dd = document.createElement('dd');
            dt.textContent = nome; dd.textContent = valor;
            dl.append(dt, dd);
        });
        if (!dl.children.length) dl.remove();
        const sim = fundo.querySelector('[data-sim]'), nao = fundo.querySelector('[data-nao]');
        sim.textContent = opcoes.sim || 'Confirmar';
        sim.classList.add(opcoes.perigo ? 'btn-danger' : 'btn-primary');
        nao.textContent = opcoes.nao || 'Voltar';
        if (opcoes.empilhar) fundo.querySelector('.confirmar-acoes').classList.add('empilhadas');

        const responder = valor => {
            document.removeEventListener('keydown', teclas, true);
            fundo.remove();
            antes?.focus?.({ preventScroll: true });
            resolver(valor);
        };
        const teclas = e => {
            if (e.key === 'Escape') { e.preventDefault(); e.stopPropagation(); responder(false); }
            if (e.key === 'Tab') { e.preventDefault(); (document.activeElement === sim ? nao : sim).focus(); }
        };
        document.addEventListener('keydown', teclas, true);
        sim.addEventListener('click', () => responder(true));
        nao.addEventListener('click', () => responder(false));
        fundo.addEventListener('click', e => { if (e.target === fundo) responder(false); });
        document.body.appendChild(fundo);
        (opcoes.perigo ? nao : sim).focus({ preventScroll: true });
    });
}

function popupNaProximaPagina(titulo, mensagem, opcoes = {}) {
    sessionStorage.setItem('popupPendente', JSON.stringify({ titulo, mensagem, opcoes }));
}

document.addEventListener('DOMContentLoaded', () => {
    const pendente = sessionStorage.getItem('popupPendente');
    if (!pendente) return;
    sessionStorage.removeItem('popupPendente');
    try {
        const p = JSON.parse(pendente);
        mostrarPopup(String(p.titulo || ''), String(p.mensagem || ''), p.opcoes || {});
    } catch (e) { /* aviso velho ou corrompido: ignora */ }
});

/* ===== Cadastro completo: aviso, atalho e trava dos botões =====
   Quem decide é o servidor (CadastroService): ele recusa a ação com 409 + codigo CADASTRO_INCOMPLETO.
   Aqui as telas de serviço (TELAS_BLOQUEADAS) nem abrem até concluir. O que está no localStorage é uma cópia,
   refeita a cada página com GET /auth/me: mexer nela não libera nada, porque a resposta do servidor corrige. */
const AVISO_SEM_HORARIOS = 'Sem nenhum horário, seu cadastro fica incompleto: você sai das buscas e a agenda, o chat e os serviços já marcados ficam bloqueados até você marcar um horário. Para só parar de receber clientes, desligue o anúncio no Painel.';

function contaLocal() {
    if (!localStorage.getItem('token')) return null;
    try { return JSON.parse(localStorage.getItem('user') || 'null'); } catch (e) { return null; }
}

// Busca o estado real da conta. Devolve a conta, ou null se a sessão não vale mais (e então limpa o login).
// Sem rede ou com o servidor acordando, mantém o que já havia: falha de conexão não desloga ninguém.
async function sincronizarConta() {
    const token = localStorage.getItem('token');
    if (!token) return null;
    const antes = contaLocal();
    let atual;
    try {
        atual = await apiRequest('/auth/me', { skipAuthRedirect: true });
    } catch (err) {
        if (err.message !== 'Sessão expirada') return antes;
        if (localStorage.getItem('token') === token) {
            localStorage.removeItem('token');
            localStorage.removeItem('user');
        }
        return null;
    }
    // Entrou com outra conta enquanto a resposta vinha: ela não vale para a conta nova
    if (localStorage.getItem('token') !== token) return contaLocal();

    const conta = { ...antes, ...atual };
    localStorage.setItem('user', JSON.stringify(conta));
    // O papel guardado estava errado (mudou em outro aparelho ou foi editado à mão): monta a tela de novo
    if (antes && antes.role !== conta.role) location.reload();
    renderAvisoCadastro(conta);
    esconderTelasBloqueadas(conta);
    conferirAcessoDaPagina(conta);
    return conta;
}

function linkConcluirCadastro(conta) {
    return conta && conta.role === 'Cliente' ? '/pages/meu-perfil.html' : '/pages/completar-perfil.html';
}

function juntarPendencias(lista) {
    const l = lista || [];
    return l.length > 1 ? l.slice(0, -1).join(', ') + ' e ' + l[l.length - 1] : (l[0] || 'alguns dados');
}

// Faixa discreta no topo das páginas enquanto faltar algo. Some sozinha quando o servidor diz que está completo.
function renderAvisoCadastro(conta) {
    document.querySelector('.aviso-cadastro')?.remove();
    const pagina = location.pathname.split('/').pop();
    if (!conta || conta.cadastroCompleto !== false) return;
    if (['completar-perfil.html', 'login.html', 'register.html', 'video.html'].includes(pagina)) return;

    const faixa = document.createElement('aside');
    faixa.className = 'aviso-cadastro';
    faixa.setAttribute('role', 'status');
    const textos = document.createElement('div');
    const titulo = document.createElement('strong');
    titulo.textContent = 'Seu cadastro está incompleto';
    const texto = document.createElement('p');
    texto.textContent = 'Falta informar ' + juntarPendencias(conta.pendencias) + '. '
        + (conta.role === 'Cliente'
            ? 'Agenda, chat, painel e equipe são liberados quando você concluir.'
            : 'Agenda, horários, chat e painel são liberados quando você concluir, e aí seu anúncio aparece nas buscas.');
    textos.append(titulo, texto);
    const botao = document.createElement('a');
    botao.className = 'btn btn-primary';
    botao.href = linkConcluirCadastro(conta);
    botao.textContent = 'Concluir cadastro';
    faixa.append(textos, botao);
    document.querySelector('body > header')?.after(faixa);
}

function abrirAvisoCadastro(pendencias) {
    document.getElementById('cadastroModal')?.remove();
    const conta = contaLocal();
    const fundo = document.createElement('div');
    fundo.id = 'cadastroModal';
    fundo.className = 'avaliar-overlay';
    fundo.innerHTML = `
        <div class="avaliar-card" role="dialog" aria-modal="true" aria-labelledby="cadastroTitulo">
            <h3 id="cadastroTitulo">Conclua seu cadastro para continuar</h3>
            <p class="avaliar-sub">Falta informar:</p>
            <ul class="cadastro-faltas">${(pendencias || []).map(p => '<li>' + escapeHtml(p) + '</li>').join('')}</ul>
            <div class="avaliar-acoes">
                <a class="btn btn-primary" href="${linkConcluirCadastro(conta)}">Concluir cadastro</a>
                <button type="button" class="avaliar-pular">Agora não</button>
            </div>
        </div>`;
    const fechar = () => { fundo.remove(); document.removeEventListener('keydown', esc); };
    const esc = e => { if (e.key === 'Escape') fechar(); };
    fundo.addEventListener('click', e => { if (e.target === fundo) fechar(); });
    fundo.querySelector('.avaliar-pular').addEventListener('click', fechar);
    document.addEventListener('keydown', esc);
    document.body.appendChild(fundo);
    fundo.querySelector('a').focus();
}

// Antes de uma ação que exige cadastro completo: true = pode seguir; false = já mostrou o que falta.
function cadastroLiberado() {
    const conta = contaLocal();
    if (!conta || conta.cadastroCompleto !== false) return true;
    abrirAvisoCadastro(conta.pendencias);
    return false;
}

// Erro de uma ação: cadastro incompleto ganha a janela com o atalho; conteúdo ofensivo exibe popup amigável.
function mostrarErroDeAcao(err) {
    if (err.codigo === 'CADASTRO_INCOMPLETO') abrirAvisoCadastro(err.pendencias);
    else if (err.codigo === 'CONTEUDO_OFENSIVO') mostrarPopup('🚫 Mensagem não enviada', err.message, { tipo: 'aviso' });
    else if (err.codigo === 'CONTA_SUSPENSA') window.location.href = '/pages/conta-suspensa.html';
    else avisar(err.message);
}

// Telas que só abrem com o cadastro completo. Ficam livres: início, busca, conta, configurações, notificações e ajuda.
const TELAS_BLOQUEADAS = {
    'agendamentos.html': 'a Agenda', 'disponibilidade.html': 'os Horários', 'chat.html': 'o Chat', 'dashboard.html': 'o Painel',
    'propostas.html': 'as Propostas', 'minha-equipe.html': 'a Minha equipe', 'video.html': 'a chamada de vídeo'
};

function telaBloqueada(conta, caminho) {
    return conta?.cadastroCompleto === false ? TELAS_BLOQUEADAS[caminho.split('/').pop()] : undefined;
}

function mostrarMotivoDoBloqueio(tela, conta) {
    document.querySelector('.motivo-bloqueio')?.remove();
    const aviso = document.createElement('div');
    aviso.className = 'motivo-bloqueio';
    aviso.setAttribute('role', 'alert');
    aviso.textContent = '🔒 Termine o cadastro para abrir ' + tela + '. Falta informar ' + juntarPendencias(conta?.pendencias) + '.';
    document.querySelector('.container')?.prepend(aviso);
}

// Endereço digitado, favorito, link de notificação, botão voltar...: a tela nem chega a aparecer
function conferirAcessoDaPagina(conta) {
    const tela = telaBloqueada(conta, location.pathname);
    if (!tela) return;
    document.documentElement.style.visibility = 'hidden';
    sessionStorage.setItem('telaBloqueada', tela); // a próxima página explica por que veio parar nela
    location.replace(linkConcluirCadastro(conta));
}

// Os links da dock e dos menus para telas bloqueadas somem; voltam quando o cadastro fica completo
function esconderTelasBloqueadas(conta) {
    document.querySelectorAll('a[href^="/pages/"]').forEach(a =>
        a.classList.toggle('tela-bloqueada', !!telaBloqueada(conta, a.pathname)));
}

document.addEventListener('DOMContentLoaded', () => {
    const conta = contaLocal();
    esconderTelasBloqueadas(conta);
    const tela = sessionStorage.getItem('telaBloqueada');
    if (!tela || location.pathname !== linkConcluirCadastro(conta)) return;
    sessionStorage.removeItem('telaBloqueada');
    if (conta?.cadastroCompleto === false) mostrarMotivoDoBloqueio(tela, conta);
});

// Voltar do navegador pode devolver a página guardada na memória, sem rodar nada de novo
window.addEventListener('pageshow', e => { if (e.persisted) conferirAcessoDaPagina(contaLocal()); });

// Páginas que só existem para um dos papéis
function conferirPapelDaPagina(conta) {
    const pagina = location.pathname.split('/').pop();
    if (pagina === 'admin.html' && conta && conta.role !== 'ROLE_ADMIN') {
        location.replace('/pages/dashboard.html');
    } else if (conta?.role === 'ROLE_ADMIN' && pagina === 'dashboard.html') {
        location.replace('/pages/admin.html');
    } else if (conta?.role === 'Cliente' && ['completar-perfil.html', 'disponibilidade.html'].includes(pagina)) {
        location.replace('/pages/configuracoes.html'); // é lá que o cliente pede para virar profissional
    } else if (conta?.role === 'Prestador de Serviço' && pagina === 'minha-equipe.html') {
        location.replace('/pages/meu-perfil.html');
    }
}
conferirPapelDaPagina(contaLocal());
conferirAcessoDaPagina(contaLocal());

/* ── Região do aparelho em "Meus dispositivos" (ex.: Taguatinga) ──
   O site não pergunta nada: quem pede a autorização é o navegador, e nenhum site consegue pular esse aviso.
   O servidor usa a posição para achar a região e não guarda a posição. */

// Devolve o nome da região; se não der, lança um erro com a explicação pronta para mostrar
async function informarRegiao() {
    if (!navigator.geolocation) throw new Error('Este navegador não informa a localização.');
    const posicao = await new Promise((ok, falhou) => navigator.geolocation.getCurrentPosition(ok, e => falhou(new Error(
        e.code === 1 ? 'A localização está bloqueada. Toque no ícone ao lado do endereço do site, libere a localização e tente de novo.'
            : 'Não foi possível descobrir sua localização agora. Confira se ela está ligada no aparelho e tente de novo.'
    )), { timeout: 15000, maximumAge: 600000 }));
    const { latitude, longitude, accuracy } = posicao.coords;
    const { regiao } = await apiRequest('/dispositivos/atual/localizacao', {
        method: 'PUT', skipAuthRedirect: true, body: JSON.stringify({ latitude, longitude, precisaoMetros: accuracy })
    });
    if (!regiao) throw new Error('Este aparelho parece estar fora do Distrito Federal, ou não conseguiu informar onde está.');
    return regiao;
}

// Uma vez a cada login, em silêncio
async function informarRegiaoDepoisDoLogin() {
    if (!sessionStorage.getItem('informarRegiao') || !contaLocal()) return;
    try {
        await informarRegiao();
    } catch (e) { /* a tela Meus dispositivos deixa tentar de novo e explica o motivo */ }
    // Só depois da resposta: se a pessoa trocar de página antes, a próxima página continua
    sessionStorage.removeItem('informarRegiao');
}

// Uma consulta por página; as telas que dependem do estado real esperam por ela (contaPronta.then(...)).
const contaPronta = sincronizarConta();
contaPronta.then(informarRegiaoDepoisDoLogin);
