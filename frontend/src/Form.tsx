import { ArrowRight } from "lucide-react";
import { useState } from "react";
export function Form({
  action,
  children,
  button,
}: {
  action: (data: FormData) => Promise<void>;
  children: React.ReactNode;
  button: string;
}) {
  const [pending, busy] = useState(false),
    [error, fail] = useState("");
  return (
    <form
      onSubmit={async (e) => {
        e.preventDefault();
        if (pending) return;
        busy(true);
        fail("");
        try {
          await action(new FormData(e.currentTarget));
        } catch (err) {
          fail((err as Error).message);
        } finally {
          busy(false);
        }
      }}
    >
      {children}
      {error && <p role="alert">{error}</p>}
      <button className="primary" disabled={pending}>
        {pending ? "Working…" : button}
        <ArrowRight size={18} />
      </button>
    </form>
  );
}
