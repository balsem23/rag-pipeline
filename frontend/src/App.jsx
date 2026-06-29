import React, { useState, useEffect } from "react";
import "./index.css";

/* -----------------------------------------------------
   BACKEND CALL FUNCTION
----------------------------------------------------- */
async function getAnswerFromBackend(question) {
  try {
    const response = await fetch("http://localhost:8080/api/chat", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ question }), // IMPORTANT FIX
    });

    if (!response.ok) {
      const err = await response.text();
      throw new Error(err);
    }

    const data = await response.json();

    return {
      id: crypto.randomUUID(),
      role: "assistant",
      content: data.answer,
      sources: data.sources ?? [],
    };
  } catch (error) {
    console.error("Backend error:", error);

    return {
      id: crypto.randomUUID(),
      role: "assistant",
      content: "Erreur : Impossible de contacter le serveur.",
      sources: [],
    };
  }
}

/* -----------------------------------------------------
   MAIN APP
----------------------------------------------------- */
function App() {
  /* Create empty conversation */
  function createEmptyConversation() {
    return {
      id: crypto.randomUUID(),
      title: "Nouvelle discussion",
      createdAt: new Date().toISOString(),
      messages: [],
    };
  }

  /* ---------------------------------------------------
     COMBINED STATE (NO WARNINGS, PERFECT SYNC)
  --------------------------------------------------- */
  const [state, setState] = useState(() => {
    const raw = localStorage.getItem("tnlaw_conversations");
    let conversations;

    if (raw) {
      conversations = JSON.parse(raw);
    } else {
      conversations = [createEmptyConversation()];
    }

    return {
      conversations,
      activeId: conversations[0]?.id ?? null,
    };
  });

  const conversations = state.conversations;
  const activeId = state.activeId;
  const [isLoading, setIsLoading] = useState(false);

  /* ---------------------------------------------------
    SYNC LOCAL STORAGE
  --------------------------------------------------- */
  useEffect(() => {
    localStorage.setItem("tnlaw_conversations", JSON.stringify(conversations));
  }, [conversations]);

  /* Setter helpers */
  function setConversations(updater) {
    setState(prev => {
      const updated =
        typeof updater === "function"
          ? updater(prev.conversations)
          : updater;

      return {
        ...prev,
        conversations: updated,
        activeId: prev.activeId ?? updated[0]?.id ?? null,
      };
    });
  }

  function setActiveId(id) {
    setState(prev => ({
      ...prev,
      activeId: id,
    }));
  }

  const activeConversation = conversations.find(c => c.id === activeId);

  /* ---------------------------------------------------
     NEW CONVERSATION
  --------------------------------------------------- */
  function handleNewConversation() {
    const conv = createEmptyConversation();
    setConversations(prev => [conv, ...prev]);
    setActiveId(conv.id);
  }

  /* ---------------------------------------------------
     SELECT CONVERSATION
  --------------------------------------------------- */
  function handleSelectConversation(id) {
    setActiveId(id);
  }

  /* Update a conversation */
  function updateConversation(id, updater) {
    setConversations(prev =>
      prev.map(c => (c.id === id ? updater(c) : c))
    );
  }

  /* -----------------------------------------------------
     SEND MESSAGE
  ----------------------------------------------------- */
  async function handleSendMessage(text) {
    if (!text.trim() || !activeConversation || isLoading) return;

    const cleaned = text.trim();

    const userMessage = {
      id: crypto.randomUUID(),
      role: "user",
      content: cleaned,
      createdAt: new Date().toISOString(),
      sources: [],
    };

    updateConversation(activeConversation.id, conv => ({
      ...conv,
      title:
        conv.messages.length === 0
          ? cleaned.slice(0, 30) + (cleaned.length > 30 ? "..." : "")
          : conv.title,
      messages: [...conv.messages, userMessage],
    }));

    setIsLoading(true);

    const assistantMessage = await getAnswerFromBackend(cleaned);

    updateConversation(activeConversation.id, conv => ({
      ...conv,
      messages: [...conv.messages, assistantMessage],
    }));

    setIsLoading(false);
  }

  return (
    <div className="app-root">
      <Sidebar
        conversations={conversations}
        activeId={activeId}
        onSelect={handleSelectConversation}
        onNew={handleNewConversation}
      />
      <main className="chat-main">
        <ChatHeader />
        <ChatWindow
          conversation={activeConversation}
          onSend={handleSendMessage}
          isLoading={isLoading}
        />
      </main>
    </div>
  );
}

/* -----------------------------------------------------
   SIDEBAR
----------------------------------------------------- */
function Sidebar({ conversations, activeId, onSelect, onNew }) {
  return (
    <aside className="sidebar">
      <div className="sidebar-header">
        <h1 className="sidebar-title">🇹🇳 Droit Tunisien AI</h1>
        <button className="btn-primary" onClick={onNew}>
          + Nouvelle discussion
        </button>
      </div>

      <div className="sidebar-list">
        {conversations.length === 0 && (
          <div className="sidebar-empty">Aucune discussion pour l’instant.</div>
        )}

        {conversations.map(conv => (
          <button
            key={conv.id}
            className={
              "sidebar-item" +
              (conv.id === activeId ? " sidebar-item-active" : "")
            }
            onClick={() => onSelect(conv.id)}
          >
            <div className="sidebar-item-title">{conv.title}</div>
            <div className="sidebar-item-meta">
              {conv.messages.length} message{conv.messages.length > 1 ? "s" : ""}
            </div>
          </button>
        ))}
      </div>
    </aside>
  );
}

/* -----------------------------------------------------
   CHAT HEADER
----------------------------------------------------- */
function ChatHeader() {
  return (
    <header className="chat-header">
      <div>
        <h2 className="chat-title">Assistant juridique – Droit tunisien</h2>
        <p className="chat-subtitle">
          Posez vos questions juridiques (contrats, travail, famille, pénal…)
        </p>
      </div>
      <div className="chat-badge">Bêta</div>
    </header>
  );
}

/* -----------------------------------------------------
   CHAT WINDOW
----------------------------------------------------- */
function ChatWindow({ conversation, onSend, isLoading }) {
  const [input, setInput] = useState("");

  function handleSubmit(e) {
    e.preventDefault();
    if (!input.trim()) return;
    onSend(input);
    setInput("");
  }

  return (
    <section className="chat-window">

      <div className="chat-messages">
        {!conversation || conversation.messages.length === 0 ? (
          <div className="chat-empty">
            <p>Commencez une discussion sur le droit tunisien 👇</p>
          </div>
        ) : (
          conversation.messages.map(msg => (
            <MessageBubble key={msg.id} message={msg} />
          ))
        )}

        {isLoading && (
          <div className="message-row assistant">
            <div className="avatar assistant-avatar">AI</div>
            <div className="message-bubble loading">
              <span className="dot"></span>
              <span className="dot"></span>
              <span className="dot"></span>
            </div>
          </div>
        )}
      </div>

      <footer className="chat-footer">
        <form className="chat-input-bar" onSubmit={handleSubmit}>
          <textarea
            className="chat-input"
            rows={2}
            value={input}
            placeholder="Écrivez votre question juridique..."
            onChange={e => setInput(e.target.value)}
          />
          <button
            className="btn-primary chat-send-btn"
            type="submit"
            disabled={!input.trim() || isLoading}
          >
            Envoyer
          </button>
        </form>
      </footer>
    </section>
  );
}

/* -----------------------------------------------------
   MESSAGE BUBBLE
----------------------------------------------------- */
function MessageBubble({ message }) {
  const isUser = message.role === "user";
  const lines = message.content.split("\n");

  return (
    <div className={`message-row ${isUser ? "user" : "assistant"}`}>
      <div className={`avatar ${isUser ? "user-avatar" : "assistant-avatar"}`}>
        {isUser ? "Moi" : "AI"}
      </div>

      <div className="message-content">
        <div className="message-bubble">
          {lines.map((line, i) => (
            <p key={i}>{line}</p>
          ))}
        </div>

        {!isUser && message.sources && message.sources.length > 0 && (
          <div className="message-sources">
            <span className="sources-label">Sources :</span>

            <ul>
              {message.sources.map((src, i) => (
                <li key={i}>
                  {typeof src === "string" ? (
                    src
                  ) : (
                    <div>
                      <strong>{src.label ?? `Article ${src.id}`}</strong>
                      {src.url && (
                        <>
                          {" — "}
                          <a
                            href={src.url}
                            target="_blank"
                            rel="noopener noreferrer"
                          >
                            Lire l’article
                          </a>
                        </>
                      )}
                    </div>
                  )}
                </li>
              ))}
            </ul>
          </div>
        )}
      </div>
    </div>
  );
}

export default App;
