import React, { useState, useEffect, useRef } from "react";
import { createRoot } from "react-dom/client";
import { QueryClientProvider, useQuery } from "@tanstack/react-query";
import {
  ArrowRight,
  Bell,
  ArrowUpRight,
  Check,
  Copy,
  ShoppingBasket,
  UsersRound,
  TicketPercent,
  Plus,
  LogOut,
  X,
  Clock3,
  ChevronDown,
  Leaf,
  Store,
  Eye,
  EyeOff,
} from "lucide-react";
import {
  api,
  cache,
  money,
  endSession,
  type User,
  type Group,
  type Pool,
} from "./api";
import { PoolEditor, CreatePool, Offer } from "./pools";
import "@fontsource-variable/dm-sans";
import "@fontsource/fraunces/600-italic.css";
import "./style.css";
import { Demo, Walkthrough } from "./Demo";
import "./demo.css";

function Brand() {
  return (
    <div className="brand">
      <span>
        <ShoppingBasket size={26} />
        <Leaf size={15} />
      </span>
      CartPool
    </div>
  );
}
function Modal({
  close,
  children,
}: {
  close: () => void;
  children: React.ReactNode;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const el = ref.current!;
    el.showModal();
    return () => el.close();
  }, []);
  return (
    <dialog
      ref={ref}
      aria-label="CartPool"
      onCancel={close}
      onClick={(e) => {
        if (e.target === ref.current) close();
      }}
    >
      <div className="inside">
        <button className="icon dismiss" aria-label="Close" onClick={close}>
          <X />
        </button>
        {children}
      </div>
    </dialog>
  );
}
import { Google } from "./Google";
import { Form } from "./Form";
function inviteCode() {
  return location.hash.match(/^#join=([a-f0-9]{64})$/)?.[1] ?? "";
}
function poolLink() {
  const params = new URLSearchParams(location.search);
  const community = params.get("community") ?? "",
    pool = params.get("pool") ?? "";
  const uuid = /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i;
  return uuid.test(community) && uuid.test(pool) ? { community, pool } : null;
}
type Notice = {
  community: string;
  restaurant: string;
  poolId: string;
  deadline: string;
  url: string;
  state: string;
  feePaise: number;
  offers: number;
};
type EmailSettings = {
  available: boolean;
  linked: boolean;
  subscribed: boolean;
};
function EmailAlerts() {
  const [busy, wait] = useState(false);
  const [message, show] = useState("");
  const settings = useQuery({
    queryKey: ["email-settings"],
    queryFn: () => api<EmailSettings>("notifications/email"),
  });
  if (!settings.data?.available) return null;
  const { linked, subscribed } = settings.data;
  return (
    <section className="ledger">
      <h3>New order alerts</h3>
      {linked ? (
        <>
          <label className="check">
            <input
              type="checkbox"
              checked={subscribed}
              disabled={busy}
              onChange={async (e) => {
                wait(true);
                show("");
                try {
                  const updated = await api<EmailSettings>(
                    "notifications/email",
                    "PUT",
                    { subscribed: e.target.checked },
                  );
                  cache.setQueryData(["email-settings"], updated);
                  show(
                    updated.subscribed
                      ? "Email alerts enabled."
                      : "Email alerts off. You’ll still see orders in your inbox.",
                  );
                } catch {
                  show("Couldn’t save your preference. Try again.");
                } finally {
                  wait(false);
                }
              }}
            />
            Email me when my communities start an order
          </label>
          <p>
            Brevo sends the restaurant, community, closing time and a private
            order link to your account email. Turn this off anytime.
          </p>
          <small role="status">{message}</small>
        </>
      ) : (
        <p>
          Link your Google account to verify your email before turning on
          alerts.
        </p>
      )}
    </section>
  );
}
function Inbox() {
  const notices = useQuery({
    queryKey: ["notifications"],
    queryFn: () => api<Notice[]>("notifications"),
    refetchInterval: 15000,
  });
  return (
    <>
      <h2>Order notifications</h2>
      {notices.isPending ? (
        <p>Loading…</p>
      ) : notices.isError ? (
        <p role="alert">Could not load notifications.</p>
      ) : !notices.data.length ? (
        <p>New orders from your communities will appear here.</p>
      ) : (
        notices.data.map((n) => {
          const closed = Date.parse(n.deadline) <= Date.now();
          return (
            <section className="ledger" key={n.poolId}>
              <small>{n.community}</small>
              <h3>{n.restaurant}</h3>
              <p>
                {closed ? "Closed" : "Closes"}{" "}
                {new Date(n.deadline).toLocaleString("en-IN", {
                  dateStyle: "medium",
                  timeStyle: "short",
                })}
              </p>
              <p>
                {money(n.feePaise)} estimated fees for the group · {n.offers}{" "}
                {n.offers === 1 ? "offer" : "offers"}
              </p>
              <a href={n.url} className="primary">
                {closed ? "View order" : "Join now"} <ArrowRight size={17} />
              </a>
              {n.state === "FAILED" && (
                <small>Email unavailable · You can still join here</small>
              )}
              {n.state === "PREVIEW" && <small>In-app notification only</small>}
            </section>
          );
        })
      )}
    </>
  );
}
function Landing() {
  const [mode, set] = useState(poolLink() || inviteCode() ? "login" : ""),
    [show, reveal] = useState(false);
  const register = mode === "register";
  const start = () => set("register");
  return (
    <>
      <header className="wrap">
        <Brand />
        <nav>
          <a href="#how">How it works</a>
          <button className="link" onClick={() => set("login")}>
            Log in
          </button>
          <button className="primary small" onClick={start}>
            Get started <ArrowUpRight size={18} />
          </button>
        </nav>
      </header>
      <main>
        <section className="wrap hero">
          <div>
            <div className="eyebrow">
              <span /> Community ordering
            </div>
            <h1>
              Order together.
              <br />
              <em>Save together.</em>
            </h1>
            <p>
              Short of a coupon minimum? Combine dinner orders with neighbours,
              share delivery fees and see exactly what you owe.
            </p>
            <div className="hero-actions">
              <a className="primary herocta" href="#demo">
                Try demo <ArrowRight size={21} />
              </a>
              <a className="secondary herocta" href="#watch">
                Watch 1-min video
              </a>
            </div>
            <small className="trial-note">No account needed for the demo</small>
            <button className="join" onClick={() => set("login")}>
              Have an invite? <b>Join an order</b>
            </button>
          </div>
          <img
            src="/market.svg"
            alt="A smiling shopping bag full of fresh groceries and a discount coupon"
          />
        </section>
        <Walkthrough />
        <section id="how">
          <div className="wrap">
            <h2>How it works</h2>
            <div className="steps">
              {[
                [
                  UsersRound,
                  "Find your people",
                  "Create a private group for your apartment, hostel or office, or join with an invite.",
                ],
                [
                  ShoppingBasket,
                  "Build a shared order",
                  "Pick a restaurant and a closing time. Everyone adds their own items privately.",
                ],
                [
                  TicketPercent,
                  "Split the savings",
                  "See your share after offers and fees. Coordinate checkout with your group.",
                ],
              ].map(([Icon, title, desc], i) => (
                <article key={i}>
                  <span className="tile">
                    <Icon />
                  </span>
                  <div>
                    <h3>{String(title)}</h3>
                    <p>{String(desc)}</p>
                  </div>
                </article>
              ))}
            </div>
          </div>
        </section>
      </main>
      {mode && (
        <Modal
          close={() => {
            set("");
            if (poolLink() || inviteCode())
              window.history.replaceState(null, "", "/");
          }}
        >
          <h2>{register ? "Create your account" : "Welcome back"}</h2>
          <p>
            {inviteCode()
              ? "Sign in or create an account to review your community invitation."
              : register
                ? "Start a group or enter your invite after signing up."
                : poolLink()
                  ? "Sign in with your community account to open this order."
                  : "Log in to manage orders or join a community."}
          </p>
          <Google />
          <Form
            key={mode}
            button={register ? "Create account" : "Log in"}
            action={async (data) => {
              const email = String(data.get("email")).trim(),
                password = String(data.get("password"));
              if (register)
                await api("auth/register", "POST", {
                  displayName: String(data.get("name")).trim(),
                  email,
                  password,
                });
              await api(
                "auth/login",
                "POST",
                new URLSearchParams({ email, password }),
              );
              cache.setQueryData(["me"], await api<User>("auth/me"));
            }}
          >
            {register && (
              <label>
                Full name
                <input
                  required
                  name="name"
                  autoComplete="name"
                  maxLength={80}
                />
              </label>
            )}
            <label>
              Email
              <input
                name="email"
                type="email"
                required
                autoComplete="email"
                maxLength={254}
              />
            </label>
            <label>
              Password
              <div className="password">
                <input
                  name="password"
                  type={show ? "text" : "password"}
                  required
                  autoComplete={register ? "new-password" : "current-password"}
                  minLength={register ? 12 : 1}
                  maxLength={128}
                  placeholder={register ? "At least 12 characters" : ""}
                />
                <button
                  type="button"
                  aria-label="Toggle password"
                  className="icon"
                  onClick={() => reveal(!show)}
                >
                  {show ? <EyeOff /> : <Eye />}
                </button>
              </div>
            </label>
          </Form>
          <button
            className="switch"
            onClick={() => {
              reveal(false);
              set(register ? "login" : "register");
            }}
          >
            {register
              ? "Already registered? Log in"
              : "New here? Create an account"}
          </button>
        </Modal>
      )}
    </>
  );
}

function Dashboard({ user }: { user: User }) {
  const [target, clearTarget] = useState(poolLink);
  const [chosen, choose] = useState(target?.community ?? ""),
    [panel, open] = useState(inviteCode() ? "join" : ""),
    [tab, setTab] = useState("open"),
    [code, invite] = useState(""),
    [copied, copy] = useState(""),
    [error, fail] = useState("");
  const history = tab === "past";
  const past = (value: boolean) => setTab(value ? "past" : "open");
  const groups = useQuery({
    queryKey: ["groups"],
    queryFn: () => api<Group[]>("communities"),
  });
  const group = groups.data?.find((g) => g.id === chosen) ?? groups.data?.[0];
  const path = "communities/" + group?.id;
  const members = useQuery({
    queryKey: ["members", group?.id],
    queryFn: () =>
      api<{ name: string; owner: boolean; me: boolean }[]>(path + "/members"),
    enabled: !!group,
    refetchInterval: 15000,
    refetchOnMount: "always",
  });
  const pools = useQuery({
    queryKey: ["pools", group?.id],
    queryFn: () => api<Pool[]>(path + "/pools"),
    enabled: !!group,
    refetchInterval: 5000,
  });
  const selected = pools.data?.find((p) => p.id === panel);
  useEffect(() => {
    if (!target || !groups.data) return;
    const allowed = group?.id === target.community;
    if (allowed && !pools.data) return;
    const pool = allowed ? pools.data?.find((p) => p.id === target.pool) : null;
    if (pool) {
      past(pool.status !== "OPEN");
      open(pool.id);
    } else open("unavailable");
    clearTarget(null);
    window.history.replaceState(null, "", "/");
  }, [target, groups.data, group?.id, pools.data]);
  const close = () => {
    open("");
    if (inviteCode()) window.history.replaceState(null, "", "/");
    invite("");
    copy("");
  };
  const refresh = async () => {
    await pools.refetch();
    close();
  };
  const [now, tick] = useState(Date.now);
  useEffect(() => {
    const timer = setInterval(() => tick(Date.now()), 1000);
    return () => clearInterval(timer);
  }, []);
  const active = (p: Pool) => p.status === "OPEN";
  const list =
    pools.data
      ?.filter((p) => (history ? !active(p) : active(p)))
      .sort(
        (a, b) =>
          (history ? -1 : 1) *
          (Date.parse(a.deadline) - Date.parse(b.deadline)),
      ) ?? [];
  const estimates = (pools.data ?? []).filter(
    (p) => p.status === "LOCKED" && p.myDuePaise != null,
  );
  const create = panel === "create";
  const options = (
    <div className="row">
      <button className="primary" onClick={() => open("create")}>
        Create community
      </button>
      <button className="secondary" onClick={() => open("join")}>
        Join with code
      </button>
    </div>
  );
  return (
    <>
      <header className="wrap">
        <Brand />
        <nav>
          <button className="link" onClick={() => open("groups")}>
            <UsersRound size={18} />
            <span>{group?.name ?? "Communities"}</span>
            <ChevronDown size={16} />
          </button>
          <button
            className="icon"
            aria-label="Notifications"
            onClick={() => open("inbox")}
          >
            <Bell size={20} />
          </button>
          <button
            className="avatar"
            aria-label="My account"
            onClick={() => open("account")}
          >
            {user.displayName[0].toUpperCase()}
          </button>
        </nav>
      </header>
      <main className="wrap board">
        {groups.isPending ? (
          <p>Loading communities…</p>
        ) : groups.isError ? (
          <button className="secondary" onClick={() => groups.refetch()}>
            Retry loading communities
          </button>
        ) : !group ? (
          <div className="welcome">
            <img src="/market.svg" alt="" />
            <h2>Welcome, {user.displayName.split(" ")[0]}!</h2>
            <p>
              Start with a private group for people who share a pickup point.
            </p>
            {options}
          </div>
        ) : (
          <>
            <section className="banner">
              <div>
                <div className="eyebrow">Your community</div>
                <h2>{group.name}</h2>
                <div className="row">
                  <button className="primary" onClick={() => open("new")}>
                    <Plus size={19} /> Start an order
                  </button>
                  {group.owner && (
                    <button
                      className="secondary"
                      onClick={() => open("invite")}
                    >
                      <UsersRound size={18} /> Invite
                    </button>
                  )}
                </div>
              </div>
              <img src="/market.svg" alt="" />
            </section>
            <div className="tabs">
              <button
                className={tab === "open" ? "current" : ""}
                onClick={() => past(false)}
              >
                Open orders
              </button>
              <button
                className={history ? "current" : ""}
                onClick={() => past(true)}
              >
                History
              </button>
              <button
                className={tab === "members" ? "current" : ""}
                onClick={() => setTab("members")}
              >
                Members{members.data && " (" + members.data.length + ")"}
              </button>
            </div>
            {history && estimates.length > 0 && (
              <section className="ledger">
                <h3>Your order history</h3>
                <p>
                  {estimates.length} closed ·{" "}
                  {money(
                    estimates.reduce(
                      (sum, p) => sum + (p.myDiscountPaise ?? 0),
                      0,
                    ),
                  )}{" "}
                  estimated coupon discounts ·{" "}
                  {money(
                    estimates.reduce((sum, p) => sum + (p.myFeePaise ?? 0), 0),
                  )}{" "}
                  estimated fees
                </p>
                <small>
                  Based on closing estimates. Check individual receipts for
                  final payments.
                </small>
              </section>
            )}
            {tab === "members" ? (
              members.isError ? (
                <button className="secondary" onClick={() => members.refetch()}>
                  Retry loading members
                </button>
              ) : !members.data ? (
                <p>Loading members…</p>
              ) : (
                <>
                  <ul className="members">
                    {members.data.map((m, i) => (
                      <li key={i}>
                        <span className="avatar">
                          {m.name[0]?.toUpperCase()}
                        </span>
                        <strong>
                          {m.name}
                          {m.me && " (you)"}
                        </strong>
                        <small>{m.owner ? "Owner" : "Member"}</small>
                      </li>
                    ))}
                  </ul>
                  {members.data.length === 1 && (
                    <p>
                      You’re the first member. Use Invite to share a code with a
                      neighbour.
                    </p>
                  )}
                </>
              )
            ) : pools.isError ? (
              <p role="alert">Unable to refresh orders. Retrying…</p>
            ) : pools.isPending ? (
              <p>Loading orders…</p>
            ) : list.length === 0 ? (
              <section className="empty">
                <ShoppingBasket />
                <h3>{history ? "No past orders" : "No open orders yet"}</h3>
                <p>
                  {history
                    ? "Closed orders will appear here."
                    : "Choose a restaurant and a closing time. Everyone here can add their items."}
                </p>
              </section>
            ) : (
              <div className="cards">
                {list.map((p) => {
                  const mins = Math.ceil(
                    (Date.parse(p.deadline) - now) / 60000,
                  );
                  return (
                    <button
                      key={p.id}
                      className="card"
                      onClick={() => open(p.id)}
                    >
                      <div className="line">
                        <span className="tile">
                          <Store />
                        </span>
                        <small>
                          <Clock3 size={15} />
                          {history
                            ? p.status === "EXPIRED"
                              ? "Expired"
                              : "Closed"
                            : mins <= 0
                              ? "Closing…"
                              : mins < 60
                                ? mins + " min left"
                                : Math.floor(mins / 60) +
                                  "h " +
                                  (mins % 60) +
                                  "m left"}
                        </small>
                      </div>
                      <h3>{p.restaurant}</h3>
                      <p>
                        {p.participants} joined · {money(p.subtotalPaise)} in
                        items
                      </p>
                      <Offer pool={p} />
                      <div className="line foot">
                        {history
                          ? p.myDuePaise != null
                            ? "Estimate " + money(p.myDuePaise) + " · View bill"
                            : "View details"
                          : p.joined
                            ? "View my cart"
                            : "View order"}
                        <ArrowRight size={18} />
                      </div>
                    </button>
                  );
                })}
              </div>
            )}
          </>
        )}
      </main>
      {panel && (
        <Modal close={close}>
          {panel === "inbox" && <Inbox />}
          {panel === "unavailable" && (
            <>
              <h2>Order unavailable</h2>
              <p>
                Make sure you’re signed in with the account that received this
                invitation. Only community members can open it.
              </p>
            </>
          )}
          {panel === "account" && (
            <>
              <h2>{user.displayName}</h2>
              <p>{user.email}</p>
              <Google link />
              <EmailAlerts />
              <button
                className="secondary mt-6"
                onClick={async () => {
                  try {
                    await api("auth/logout", "POST");
                    endSession();
                  } catch {
                    fail("Unable to log out. Try again.");
                  }
                }}
              >
                <LogOut size={18} /> Log out
              </button>
              {error && <p role="alert">{error}</p>}
            </>
          )}
          {panel === "groups" && (
            <>
              <h2>Communities</h2>
              {groups.data?.map((g) => (
                <button
                  className="line group"
                  key={g.id}
                  onClick={() => {
                    choose(g.id);
                    past(false);
                    close();
                  }}
                >
                  {g.name}
                  {group?.id === g.id && <Check />}
                </button>
              ))}
              {options}
            </>
          )}
          {(create || panel === "join") && (
            <>
              <h2>{create ? "Create a community" : "Join a community"}</h2>
              <Form
                button={create ? "Create community" : "Join community"}
                action={async (data) => {
                  const value = String(data.get("value")).trim();
                  const g = await api<Group>(
                    create ? "communities" : "communities/join",
                    "POST",
                    create ? { name: value } : { code: value },
                  );
                  await groups.refetch();
                  choose(g.id);
                  past(false);
                  close();
                }}
              >
                <label>
                  {create ? "Community name" : "Invite code"}
                  <input
                    name="value"
                    defaultValue={create ? "" : inviteCode()}
                    required
                    maxLength={create ? 100 : 128}
                    placeholder={
                      create
                        ? "Green Valley Apartments"
                        : "Paste your single-use code"
                    }
                  />
                </label>
              </Form>
            </>
          )}
          {panel === "invite" && (
            <>
              <h2>Invite a neighbour</h2>
              <p>
                Each code works once and expires in 24 hours. Share it
                privately.
              </p>
              {code ? (
                <>
                  <label>
                    Private invitation link
                    <input
                      readOnly
                      value={location.origin + "/#join=" + code}
                      onFocus={(e) => e.target.select()}
                    />
                  </label>
                  <button
                    className="primary"
                    onClick={async (e) => {
                      const link =
                        e.currentTarget.previousElementSibling?.querySelector(
                          "input",
                        );
                      try {
                        await navigator.clipboard.writeText(
                          location.origin + "/#join=" + code,
                        );
                        copy("link");
                      } catch {
                        link?.select();
                      }
                    }}
                  >
                    <Copy size={18} />
                    {copied === "link" ? "Link copied" : "Copy invite link"}
                  </button>
                  <textarea
                    aria-label="Invite code"
                    readOnly
                    value={code}
                    onFocus={(e) => e.target.select()}
                  />
                  <button
                    className="primary"
                    onClick={async () => {
                      try {
                        await navigator.clipboard.writeText(code);
                        copy("code");
                      } catch {
                        document.querySelector("textarea")?.select();
                      }
                    }}
                  >
                    <Copy size={18} />
                    {copied === "code" ? "Copied" : "Copy code"}
                  </button>
                </>
              ) : (
                <Form
                  button="Generate code"
                  action={async () =>
                    invite(
                      (await api<{ code: string }>(path + "/invites", "POST"))
                        .code,
                    )
                  }
                >
                  {null}
                </Form>
              )}
            </>
          )}
          {panel === "new" && (
            <CreatePool
              path={path}
              done={async (id) => {
                past(false);
                await pools.refetch();
                open(id);
              }}
            />
          )}
          {selected && <PoolEditor pool={selected} now={now} done={refresh} />}
        </Modal>
      )}
    </>
  );
}
function Account() {
  const me = useQuery({
    queryKey: ["me"],
    queryFn: () => api<User | null>("auth/me"),
    refetchOnWindowFocus: false,
  });
  if (me.isPending) return <div className="welcome">Opening CartPool…</div>;
  if (me.isError)
    return (
      <div className="welcome">
        <p>CartPool cannot reach the server.</p>
        <button className="primary" onClick={() => me.refetch()}>
          Retry
        </button>
      </div>
    );
  return me.data ? <Dashboard user={me.data} /> : <Landing />;
}
function App() {
  const [demo, showDemo] = useState(location.hash === "#demo");
  useEffect(() => {
    const change = () => showDemo(location.hash === "#demo");
    window.addEventListener("hashchange", change);
    return () => window.removeEventListener("hashchange", change);
  }, []);
  if (!demo) return <Account />;
  return (
    <>
      <header className="wrap">
        <Brand />
        <a href="/" className="secondary small">
          Exit demo <X size={16} />
        </a>
      </header>
      <Demo />
    </>
  );
}
createRoot(document.getElementById("root")!).render(
  <QueryClientProvider client={cache}>
    <App />
  </QueryClientProvider>,
);
