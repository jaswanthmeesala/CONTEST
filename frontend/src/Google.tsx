import { useEffect, useRef, useState } from "react";
import { api, cache, type User } from "./api";

type GoogleApi = {
  initialize(config: {
    client_id: string;
    nonce: string;
    callback: (value: { credential: string }) => void;
  }): void;
  renderButton(node: HTMLElement, options: Record<string, string>): void;
};
let loading: Promise<GoogleApi> | undefined;
function googleApi() {
  return (loading ??= new Promise<GoogleApi>((resolve, reject) => {
    const script = document.createElement("script");
    script.src = "https://accounts.google.com/gsi/client";
    script.onload = () =>
      resolve(
        (
          window as unknown as Window & {
            google: { accounts: { id: GoogleApi } };
          }
        ).google.accounts.id,
      );
    script.onerror = () => {
      loading = undefined;
      reject(new Error("Could not load Google."));
    };
    document.head.append(script);
  }));
}

export function Google({ link = false }: { link?: boolean }) {
  const button = useRef<HTMLDivElement>(null);
  const [message, show] = useState("");
  const [enabled, enable] = useState(false);
  useEffect(() => {
    let active = true;
    async function setup() {
      const { clientId, nonce } = await api<{
        clientId?: string;
        nonce: string;
      }>("auth/google");
      if (!clientId || !active) return;
      enable(true);
      const google = await googleApi();
      if (!active || !button.current) return;
      google.initialize({
        client_id: clientId,
        nonce,
        callback: async ({ credential }) => {
          if (!active) return;
          try {
            await api(link ? "auth/google/link" : "auth/google", "POST", {
              credential,
            });
            if (link) {
              show("Google is linked. You can use it next time.");
              await cache.invalidateQueries({ queryKey: ["email-settings"] });
            } else cache.setQueryData(["me"], await api<User>("auth/me"));
          } catch (err) {
            show((err as Error).message);
          }
        },
      });
      google.renderButton(button.current, {
        theme: "outline",
        size: "large",
        shape: "pill",
        text: "continue_with",
      });
    }
    setup().catch(() => {
      if (active) show("Google sign-in is unavailable. Try again later.");
    });
    return () => {
      active = false;
    };
  }, [link]);
  return (
    <div hidden={!enabled && !message} className="google">
      {link && <p>Link Google using the same email as this account.</p>}
      <div ref={button} />
      {message && <p role="status">{message}</p>}
      {!link && <small>or use your email</small>}
    </div>
  );
}
