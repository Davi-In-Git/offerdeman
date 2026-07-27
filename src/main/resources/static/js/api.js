const API_BASE = '/api';

async function apiRequest(endpoint, options = {}) {
    const token = localStorage.getItem('token');
    const headers = { 'Content-Type': 'application/json', ...options.headers };
    if (token) headers['Authorization'] = `Bearer ${token}`;

    const res = await fetch(`${API_BASE}${endpoint}`, { ...options, headers });

    if (res.status === 401 || res.status === 403) {
        localStorage.removeItem('token');
        localStorage.removeItem('user');
        window.location.href = '/pages/login.html';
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

    const menuHtml = isLoggedIn ? `
        <div class="dots-menu">
            <button class="dots-btn" aria-label="Menu de opções" aria-expanded="false" aria-haspopup="true">⋮</button>
            <div class="dropdown-menu">
                <div class="dropdown-header">
                    <div class="dd-name">${user.nome || ''}</div>
                    <div class="dd-email">${user.email || ''}</div>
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

    if (!isLoggedIn) {
        const criarBtn = document.getElementById('criarContaBtn');
        criarBtn.addEventListener('click', (e) => {
            e.preventDefault();
            menu.classList.remove('open');
            btn.setAttribute('aria-expanded', 'false');
            showRoleModal();
        });
    }

    const btn = nav.querySelector('.dots-btn');
    const menu = nav.querySelector('.dropdown-menu');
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
