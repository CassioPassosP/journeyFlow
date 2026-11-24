import { escapeHtml } from "../utils/dom.js";

function points(value) {
  return `${Number(value).toLocaleString("pt-BR")} pontos`;
}

function formatCompletionDate(value) {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "data não informada" : new Intl.DateTimeFormat("pt-BR", {
    dateStyle: "short",
    timeStyle: "short"
  }).format(date);
}

function employeeCharacter(employee) {
  const gender = String(employee.gender || employee.sex || "").toLocaleLowerCase("pt-BR");
  return ["f", "female", "woman", "feminino", "mulher"].includes(gender)
    ? "assets/employee-girl.png"
    : "assets/employee-boy.png";
}

function pageHeading(title, subtitle) {
  return `
    <header class="employee-page-heading">
      <h1>${title}</h1>
      <span>${subtitle}</span>
    </header>
  `;
}

function historyItems(history, limit = history.length) {
  return history
    .filter((item) => !item.label.toLocaleLowerCase("pt-BR").includes("sugest"))
    .slice(0, limit)
    .map((item) => `
    <li class="employee-history-item">
      <span class="employee-history-item__icon" aria-hidden="true">${escapeHtml(item.emoji)}</span>
      <span class="employee-history-item__copy"><strong>${escapeHtml(item.label)}</strong><small>${escapeHtml(item.date)}</small></span>
      ${item.points > 0 ? `<strong class="employee-history-item__points">+${escapeHtml(item.points)}</strong>` : ""}
    </li>
    `).join("");
}

function shouldOfferConversationCompletion(messages) {
  const lastMessage = messages[messages.length - 1];
  if (!lastMessage || lastMessage.author !== "bot") return true;

  const text = lastMessage.text;
  return !text.startsWith("Identifiquei que talvez seja importante oferecer um acompanhamento humano.")
    && !text.startsWith("Obrigado por compartilhar como está sua jornada. A conversa foi concluída;")
    && !text.startsWith("Obrigado por compartilhar. A conversa foi concluída.")
    && !text.startsWith("Obrigado por confirmar. O RH recebeu apenas")
    && !text.startsWith("Entendido. Não encaminhei o pedido.");
}

function employeeNoticeClass(notice) {
  return notice.startsWith("A análise não foi concluída")
    ? "employee-notice employee-notice--error"
    : "employee-notice";
}

function conversation(messages, { compact = false, notice = "", emotionConsent = null } = {}) {
  const visibleMessages = compact ? messages.slice(-4) : messages;
  const busy = notice === "JourneyFlow está respondendo…" || notice.startsWith("Transcrevendo o áudio");
  const canComplete = shouldOfferConversationCompletion(messages);
  return `
    <section class="employee-conversation" aria-label="Conversa com JourneyFlow">
      ${compact ? "" : `
        <div class="employee-conversation__heading">
          <span class="employee-bot-avatar" aria-hidden="true">🤖</span>
          <div><h2>Converse com a JourneyFlow</h2><p>Responda às perguntas e ganhe pontos. Compartilhe suas ideias conosco.</p></div>
        </div>
      `}
      <div class="employee-chat-log" aria-live="polite">
        ${visibleMessages.length ? "" : '<p class="employee-chat-empty">Nenhuma mensagem ainda. Escreva abaixo para começar a conversa.</p>'}
        ${visibleMessages.map((message) => `
          <article class="employee-chat-message employee-chat-message--${message.author === "employee" ? "employee" : "bot"}">
            ${message.author === "bot" ? '<span class="employee-bot-avatar" aria-hidden="true">🤖</span>' : ""}
            <div class="employee-chat-message__body">
              ${message.source === "AUDIO" ? '<small class="employee-chat-message__source">Transcrição de áudio</small>' : ""}
              <p>${escapeHtml(message.text)}</p>
              <time>${escapeHtml(message.time)}</time>
              ${message.answers ? `<div class="employee-chat-answers">${message.answers.map((answer) => `<button type="button" data-employee-answer="${escapeHtml(answer)}">${escapeHtml(answer)}</button>`).join("")}</div>` : ""}
              ${message.actions ? `<div class="employee-chat-actions">${message.actions.map((action) => `<button type="button" data-employee-action="${escapeHtml(action)}">${escapeHtml(action)}</button>`).join("")}</div>` : ""}
            </div>
          </article>
        `).join("")}
        ${canComplete ? `<div class="employee-chat-controls"><button type="button" class="employee-button employee-button--primary" data-employee-finish${busy ? " disabled" : ""}>Concluir conversa</button></div>` : ""}
      </div>
      ${compact ? '<a class="employee-conversation__full-history" href="#employee/conversation">Ver conversa completa</a>' : ""}
      ${notice ? `<p class="${employeeNoticeClass(notice)}" role="status">${escapeHtml(notice)}</p>` : ""}
      ${compact ? "" : `
        <section class="employee-voice-consent" aria-labelledby="voice-consent-title">
          <h3 id="voice-consent-title">Análise emocional pela voz</h3>
          <p>O áudio é convertido em texto e enviado ao Gemini para entrar na conversa. Se você autorizar, o sistema também estima sinais vocais como indício probabilístico, sem diagnóstico. Esse uso é opcional e pode ser revogado a qualquer momento. Ao revogar, novas análises param e resultados pendentes não são armazenados; uma chamada já enviada ao provedor pode concluir.</p>
          <p class="employee-voice-consent__status">${emotionConsent?.consent
            ? `Ativa desde ${escapeHtml(formatDateTime(emotionConsent.acceptedAt))}. Versão do aviso: ${escapeHtml(emotionConsent.textVersion || "atual")}.`
            : `Desativada. Versão do aviso disponível: ${escapeHtml(emotionConsent?.textVersion || "atual")}.`}</p>
          <button type="button" class="employee-voice-consent__button" data-voice-emotion-consent="${emotionConsent?.consent ? "revoke" : "accept"}">
            ${emotionConsent?.consent ? "Revogar consentimento" : "Concordo e ativo a análise emocional"}
          </button>
          ${emotionConsent?.acceptedAt ? '<button type="button" class="employee-voice-consent__button" data-delete-emotion-history>Apagar meu histórico emocional</button>' : ""}
        </section>
      `}
      <form class="employee-chat-compose" data-employee-chat-form>
        <label class="visually-hidden" for="employee-message">Digite sua mensagem</label>
        <input id="employee-message" name="message" maxlength="500" placeholder="Digite sua mensagem..." autocomplete="off" required${busy ? " disabled" : ""}>
        <button type="submit" aria-label="Enviar mensagem"${busy ? " disabled" : ""}>➤</button>
      </form>
      <div class="employee-audio-controls">
        <button type="button" class="employee-audio-controls__button" data-audio-start${busy ? " disabled" : ""}>🎙 Gravar áudio</button>
        <button type="button" class="employee-audio-controls__button" data-audio-stop hidden>Parar gravação</button>
        <p class="employee-audio-controls__status" data-audio-status role="status">O áudio será convertido em texto e enviado ao chat. O processamento é feito pelo Gemini, um provedor externo.</p>
      </div>
      <p class="employee-chat-privacy">Suas mensagens são processadas pelo Gemini. Ao concluir, a plataforma analisa se cabe acompanhamento; se for necessário oferecer contato do RH, pedirá sua autorização antes de enviar qualquer alerta. O relato não é incluído no alerta. A análise emocional é um indício probabilístico para sugerir acompanhamento humano, nunca um diagnóstico ou decisão automática.</p>
    </section>
  `;
}

function renderHome(container, employee, messages, notice) {
  container.innerHTML = `
    <div class="employee-dashboard">
      <div class="employee-main-column">
        <section class="employee-welcome">
          <div><span class="employee-welcome__wave" aria-hidden="true">👋</span><h1>Olá, ${escapeHtml(employee.name.split(/\s+/)[0])}!</h1>
            <p>Acompanhe seus pontos, atividades e conteúdos da sua jornada.</p></div>
          <div class="employee-welcome__art" aria-hidden="true"><img class="employee-welcome__character" src="${employeeCharacter(employee)}" alt=""></div>
        </section>
        ${conversation(messages, { compact: true, notice, emotionConsent: employee.emotionConsent })}
        <section class="employee-tips">
          <h2>👍 Como participar</h2>
          <div><article><span>🗨️</span><p><strong>Participe da jornada</strong><small>Ganhe 5 pontos na primeira conversa analisada do dia</small></p></article>
            <article><span>⭐</span><p><strong>Conte sua experiência</strong><small>Sua opinião faz a diferença</small></p></article></div>
        </section>
      </div>
      <aside class="employee-side-column">
        <a class="employee-points-card" href="#employee/progress"><span aria-hidden="true">⭐</span><div><small>Meus pontos</small><strong>${escapeHtml(employee.points)} <i aria-hidden="true">›</i></strong></div></a>
        <a class="employee-continue" href="#employee/conversation"><span aria-hidden="true">🎯</span><span><strong>Conversa</strong><small>Compartilhe como está sendo sua jornada de trabalho.</small></span><i aria-hidden="true">›</i></a>
        <section class="employee-side-card employee-history-card">
          <header><h2>◷ Atividades recentes</h2></header>
          <ul>${historyItems(employee.history, 5) || '<li class="empty-state">Nenhuma atividade registrada.</li>'}</ul>
        </section>
        ${notice ? `<p class="${employeeNoticeClass(notice)}" role="status">${escapeHtml(notice)}</p>` : ""}
      </aside>
    </div>
  `;
}

function renderProgress(container, employee) {
  container.innerHTML = `
    ${pageHeading("Meu progresso", "Saldo e atividades registrados na sua conta.")}
    <section class="employee-progress-summary"><article><span>⭐</span><small>Saldo atual</small><strong>${escapeHtml(points(employee.points))}</strong></article><article><span>💬</span><small>Atividades registradas</small><strong>${escapeHtml(employee.history.length)}</strong></article></section>
    <section class="employee-progress-panel"><h2>Histórico de pontos</h2><ul>${historyItems(employee.history) || '<li class="empty-state">Nenhuma atividade registrada.</li>'}</ul></section>
  `;
}

function daysSince(startDate) {
  if (!startDate) return 0;
  const start = new Date(`${startDate}T00:00:00`);
  if (Number.isNaN(start.getTime())) return 0;
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  return Math.max(0, Math.floor((today.getTime() - start.getTime()) / 86400000));
}
function renderPills(container, data, notice) {
  const completedPillIds = new Set(data.pillProgress.map((progress) => String(progress.pillId)));
  const elapsedDays = daysSince(data.currentEmployee.startDate);
  const pills = [...data.pills].sort((a, b) => a.dayFrom - b.dayFrom || a.id - b.id);
  const completedCount = pills.filter((pill) => completedPillIds.has(String(pill.id))).length;
  const cards = pills.map((pill) => {
    const completed = completedPillIds.has(String(pill.id));
    const available = Number(pill.dayFrom) <= elapsedDays;
    let options;
    let quizCorrect;
    try {
      options = parseQuizOptions(pill.quizOptions);
      quizCorrect = Number(pill.quizCorrect);
      if (!Number.isInteger(quizCorrect) || quizCorrect < 0 || quizCorrect >= options.length) {
        throw new Error(`O gabarito da pílula "${pill.title}" está fora das opções disponíveis.`);
      }
    } catch (error) {
      // Uma pílula mal cadastrada não deve apagar a lista inteira.
      console.error(error);
      return `
        <article class="employee-pill-card">
          <header class="employee-pill-card__heading">
            <span class="employee-pill-card__icon" aria-hidden="true">💊</span>
            <div><p>Dia ${escapeHtml(pill.dayFrom)}</p><h2>${escapeHtml(pill.title)}</h2></div>
          </header>
          <p class="employee-pill-card__locked">Esta pílula está indisponível no momento. Avise o gestor se o problema continuar.</p>
        </article>
      `;
    }
    return `
      <article class="employee-pill-card${completed ? ' employee-pill-card--completed' : ''}">
        <header class="employee-pill-card__heading">
          <span class="employee-pill-card__icon" aria-hidden="true">${completed ? '✓' : '💊'}</span>
          <div><p>Dia ${escapeHtml(pill.dayFrom)}</p><h2>${escapeHtml(pill.title)}</h2></div>
          <span class="employee-pill-card__status">${status}</span>
        </header>
        <div class="employee-pills-overview__track" role="progressbar" aria-label="Progresso: ${escapeHtml(pill.title)}" aria-valuenow="${progressValue}" aria-valuemin="0" aria-valuemax="100">
          <span style="width:${progressValue}%"></span>
        </div>
        <p class="employee-pill-card__feedback">${progressText}</p>
      </article>
    `;
  }).join('');

  container.innerHTML = `
    ${pageHeading('Pílulas de conhecimento', 'Acompanhe seu progresso. Os quizzes e as respostas ficam na conversa.')}
    <section class="employee-pills-overview">
      <span aria-hidden="true">💊</span>
      <div><strong>${completedCount} de ${pills.length}</strong><small>pílulas concluídas</small></div>
      <div class="employee-pills-overview__track" role="progressbar" aria-label="Progresso das pílulas" aria-valuenow="${pills.length ? Math.round((completedCount / pills.length) * 100) : 0}" aria-valuemin="0" aria-valuemax="100">
        <span style="width:${pills.length ? (completedCount / pills.length) * 100 : 0}%"></span>
      </div>
    </section>
    ${notice ? `<p class="employee-notice" role="status">${escapeHtml(notice)}</p>` : ''}
    <section class="employee-pills-list" aria-label="Progresso das pílulas de conhecimento">
      ${cards || '<p class="employee-pill-empty">Ainda não há pílulas de conhecimento disponíveis.</p>'}
    </section>
  `;
}
export function renderEmployeePage(container, data, page, messages, notice) {
  const employee = { ...data.employee, ...data.user, role: data.employee.role, name: data.user.name, email: data.user.email };
  const employeeMessages = messages.map((message) => ({
    ...message,
    text: message.text.replaceAll("{role}", employee.role)
  }));
  if (page === "conversation") {
    container.innerHTML = `${pageHeading("Conversa", "Compartilhe como está sendo sua jornada de trabalho.")}${conversation(employeeMessages, { notice, emotionConsent: data.employee.emotionConsent })}`;
  } else if (page === "progress") {
    renderProgress(container, employee);
  } else if (page === "pills") {
    renderPills(container, data, notice);
  } else {
    renderHome(container, employee, employeeMessages, notice);
  }
}
