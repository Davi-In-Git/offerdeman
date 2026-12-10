const API_BASE = '/api';

function applyTheme(theme) {
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem('theme', theme);
}

function initTheme() {
    const saved = localStorage.getItem('theme') || 'light';
    applyTheme(saved);
}

initTheme();

async function apiRequest(endpoint, options = {}) {
    const token = localStorage.getItem('token');
    const headers = { 'Content-Type': 'application/json', ...options.headers };
    if (token) headers['Authorization'] = `Bearer ${token}`;

    const res = await fetch(`${API_BASE}${endpoint}`, { ...options, headers });

    if (res.status === 401 || res.status === 403) {
        if (!options.skipAuthRedirect) {
            localStorage.removeItem('token');
            localStorage.removeItem('user');
            window.location.href = '/pages/login.html';
        }
        throw new Error('Sessão expirada');
    }

    if (!res.ok) {
        const error = await res.json().catch(() => ({ message: 'Erro no servidor' }));
        if (error.errors) {
            const msgs = Object.values(error.errors).join('; ');
            throw new Error(msgs || `Erro ${res.status}`);
        }
        throw new Error(error.message || `Erro ${res.status}`);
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
        html = '📍 Mostrando só os profissionais que atendem <strong>' + user.regiaoLabel + '</strong>. <a href="/pages/meu-perfil.html">Alterar meu local</a>';
    } else if (user.role === 'Cliente') {
        html = '📍 Informe onde você mora para ver só os profissionais que atendem o seu local. <a href="/pages/meu-perfil.html">Informar agora</a>';
    }

    el.innerHTML = html;
    el.style.display = html ? 'block' : 'none';
}

function logout() {
    localStorage.removeItem('token');
    localStorage.removeItem('user');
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

    async function atualizarContador() {
        try {
            const total = await apiRequest('/notificacoes/nao-lidas', { skipAuthRedirect: true });
            badge.textContent = total > 9 ? '9+' : total;
            badge.style.display = total > 0 ? 'inline-flex' : 'none';
        } catch (e) {
            bell.remove();
        }
    }

    atualizarContador();
    setInterval(atualizarContador, 30000);
}

function showRoleModal() {
    if (document.getElementById('roleModal')) return;
    const modal = document.createElement('div');
    modal.id = 'roleModal';
    modal.style.cssText = 'position:fixed;top:0;left:0;right:0;bottom:0;background:rgba(0,0,0,0.5);z-index:3000;display:flex;align-items:center;justify-content:center';
    modal.innerHTML = `
        <div style="background:white;border-radius:16px;padding:32px;max-width:380px;width:90%;box-shadow:0 12px 40px rgba(0,0,0,0.2);text-align:center">
            <h3 style="color:#2c3e50;margin-bottom:6px">Criar Conta</h3>
            <p style="color:#888;margin-bottom:24px;font-size:0.9rem">Como você quer usar o Offerdeman?</p>
            <a href="/pages/register.html" style="display:block;padding:16px;border:2px solid #e0e0e0;border-radius:10px;text-decoration:none;color:#333;margin-bottom:12px;transition:border-color 0.2s" onmouseover="this.style.borderColor='#3498db'" onmouseout="this.style.borderColor='#e0e0e0'">
                <div style="font-size:1.5rem;margin-bottom:4px">🛒</div>
                <strong>Quero Contratar</strong>
                <div style="font-size:0.8rem;color:#888;margin-top:2px">Encontre profissionais para seus serviços</div>
            </a>
            <a href="/pages/register.html?role=prestador" style="display:block;padding:16px;border:2px solid #e0e0e0;border-radius:10px;text-decoration:none;color:#333;transition:border-color 0.2s" onmouseover="this.style.borderColor='#27ae60'" onmouseout="this.style.borderColor='#e0e0e0'">
                <div style="font-size:1.5rem;margin-bottom:4px">🛠️</div>
                <strong>Sou Profissional</strong>
                <div style="font-size:0.8rem;color:#888;margin-top:2px">Divulgue seus serviços para clientes no DF</div>
            </a>
            <button onclick="this.closest('#roleModal').remove()" style="margin-top:16px;background:none;border:none;color:#999;cursor:pointer;font-size:0.9rem">Cancelar</button>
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
            overlay.querySelector('.avaliar-card').innerHTML = `
                <div style="font-size:2.4rem">🎉</div>
                <h3 style="margin:8px 0 4px">Obrigado pela avaliação!</h3>
                <p class="avaliar-sub">Ela ajuda outros clientes a escolher bem.</p>
                <div class="avaliar-acoes"><button type="button" class="btn btn-primary" id="avaliarFechar">Fechar</button></div>`;
            overlay.querySelector('#avaliarFechar').addEventListener('click', () => terminar(true));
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
