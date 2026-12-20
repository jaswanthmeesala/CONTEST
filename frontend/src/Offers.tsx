import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Plus, Trash2, TicketPercent, Sparkles } from "lucide-react";
import { api, money, type Pool, type Basket } from "./api";
export type Rule = {
  code: string;
  percent: number | null;
  minimumPaise: number;
  capPaise: number;
};
export type Comparison = {
  offers: Rule[];
  selected: number | null;
  discountPaise: number;
};
type Split = {
  mine: boolean;
  itemsPaise: number;
  discountPaise: number;
  feePaise: number;
  duePaise: number;
};
export function OfferFields() {
  const [useHostedAi, consent] = useState(false);
  const options = useQuery({
    queryKey: ["offer-options"],
    queryFn: () => api<{ hosted: boolean }>("offers/options"),
  });
  const [offers, set] = useState<(Partial<Rule> & { key: string })[]>([]);
  const [text, paste] = useState(""),
    [busy, wait] = useState(false),
    [msg, tell] = useState("");
  return (
    <section className="coupons">
      <h3>Add your own offers</h3>
      <p>Optional · We use the single biggest discount at closing time.</p>
      <details>
        <summary>
          <Sparkles size={16} /> Paste offers
        </summary>
        <p>
          One offer per line. Try “Shop for ₹500 and get ₹100 off”. Common
          formats work without AI.
        </p>
        {options.data?.hosted && (
          <>
            <label className="check">
              <input
                type="checkbox"
                checked={useHostedAi}
                disabled={busy}
                onChange={(e) => consent(e.target.checked)}
              />
              Use AI for unfamiliar offers
            </label>
            <p>
              Only unrecognized lines go to Groq for GPT-OSS suggestions. Use
              public coupon text only. Leave out personal details and private
              codes.
            </p>
          </>
        )}
        <textarea
          disabled={busy}
          placeholder="60% off above ₹179, max ₹110&#10;Flat ₹100 off above ₹349"
          aria-label="Paste offers"
          maxLength={1600}
          value={text}
          onChange={(e) => paste(e.target.value)}
        />
        <button
          type="button"
          className="secondary"
          disabled={!text.trim() || busy}
          onClick={async () => {
            wait(true);
            tell("");
            try {
              const lines = text.split(/\r?\n/);
              if (lines.filter((l) => l.trim()).length + offers.length > 20) {
                tell(
                  "Up to 20 offers per order. Remove a few lines or existing offers.",
                );
                return;
              }
              const {
                offers: result,
                unresolved,
                modelUnavailable,
                aiSuggestions,
              } = await api<{
                offers: Rule[];
                unresolved: number[];
                modelUnavailable: boolean;
                aiSuggestions: number;
              }>("offers/extract", "POST", {
                text,
                useHostedAi: useHostedAi && !!options.data?.hosted,
              });
              set((old) => [
                ...old,
                ...result.map((o, i) => ({
                  ...o,
                  code: "Offer " + (old.length + i + 1),
                  key: crypto.randomUUID(),
                })),
              ]);
              paste(unresolved.map((i) => lines[i - 1]).join("\n"));
              tell(
                (result.length
                  ? "Added " + result.length + ". Check the fields below. "
                  : "") +
                  (aiSuggestions
                    ? aiSuggestions +
                      " suggested by AI. Verify amounts and eligibility. "
                    : "") +
                  (unresolved.length
                    ? (modelUnavailable
                        ? "Automatic extraction unavailable. "
                        : "") +
                      "Check original lines " +
                      unresolved.join(", ") +
                      ". Rephrase the remaining offers or enter them manually."
                    : ""),
              );
            } catch (err) {
              tell(
                (err as Error).message + " Your pasted offers are still here.",
              );
            } finally {
              wait(false);
            }
          }}
        >
          {busy ? "Reading…" : "Extract offers"}
        </button>
        <p role="status">{msg}</p>
      </details>
      {offers.map((o, i) => (
        <fieldset key={o.key}>
          <div className="line">
            Offer {i + 1}
            <button
              type="button"
              aria-label={"Remove offer " + (i + 1)}
              className="icon"
              onClick={() => set(offers.filter((a) => a.key !== o.key))}
            >
              <Trash2 size={17} />
            </button>
          </div>
          <div className="pair">
            <label>
              Code or label
              <input
                maxLength={36}
                name={"code" + i}
                placeholder={"Offer " + (i + 1)}
                defaultValue={o.code}
              />
            </label>
            <label>
              Type
              <select
                value={o.percent === null ? "flat" : "percent"}
                onChange={(e) =>
                  set(
                    offers.map((x) =>
                      x.key === o.key
                        ? {
                            ...x,
                            percent:
                              e.target.value === "flat" ? null : undefined,
                          }
                        : x,
                    ),
                  )
                }
              >
                <option value="percent">Percentage</option>
                <option value="flat">Flat ₹</option>
              </select>
            </label>
          </div>
          <div className="pair">
            {o.percent !== null && (
              <label>
                Off (%)
                <input
                  type="number"
                  name={"percent" + i}
                  min={1}
                  max={100}
                  required
                  defaultValue={o.percent}
                />
              </label>
            )}
            <label>
              Min. bill (₹)
              <input
                type="number"
                name={"min" + i}
                required
                min={0}
                max={1000000}
                step=".01"
                defaultValue={
                  o.minimumPaise == null ? "" : o.minimumPaise / 100
                }
              />
            </label>
            <label>
              {o.percent === null ? "Flat off (₹)" : "Max off (₹)"}
              <input
                type="number"
                name={"cap" + i}
                required
                min={0.01}
                max={1000000}
                step=".01"
                defaultValue={o.capPaise == null ? "" : o.capPaise / 100}
              />
            </label>
          </div>
        </fieldset>
      ))}
      <button
        type="button"
        className="link"
        disabled={busy || offers.length >= 20}
        onClick={() => set([...offers, { key: crypto.randomUUID() }])}
      >
        <Plus size={17} />
        {offers.length ? "Add another offer" : "Add offer"}
      </button>
    </section>
  );
}
export function Offer({
  pool: p,
  detail = false,
}: {
  pool: Pool;
  detail?: boolean;
}) {
  const legacy =
    p.couponPercent == null
      ? null
      : {
          percent: p.couponPercent,
          minimumPaise: p.minimumPaise!,
          capPaise: p.capPaise!,
          code: "Coupon",
        };
  const eligible = legacy && p.subtotalPaise >= legacy.minimumPaise;
  const { offers, selected, discountPaise } = p.comparison ?? {
    offers: legacy ? [legacy] : [],
    selected: eligible ? 0 : null,
    discountPaise: eligible
      ? Math.min(
          legacy.capPaise,
          Math.floor((p.subtotalPaise * legacy.percent) / 100),
        )
      : 0,
  };
  const best = selected == null ? null : offers[selected];
  const nearest = offers
    .slice()
    .sort((a, b) => a.minimumPaise - b.minimumPaise)[0];
  const summary = best
    ? best.code + " · " + money(discountPaise) + " off"
    : nearest
      ? money(Math.max(0, nearest.minimumPaise - p.subtotalPaise)) +
        " to first offer"
      : "No coupon";
  if (!detail)
    return (
      <div className="offer">
        <div>
          <TicketPercent size={18} />
          {summary}
        </div>
        {offers.map((o, i) => (
          <section key={i} className="meter">
            <div className="line">
              <span>
                {o.code}
                {selected === i ? " · Best" : ""}
              </span>
              <span>
                {p.subtotalPaise >= o.minimumPaise
                  ? "Minimum reached"
                  : money(o.minimumPaise - p.subtotalPaise) + " to go"}
              </span>
            </div>
            <progress
              aria-label={o.code}
              max={o.minimumPaise || 1}
              value={o.minimumPaise ? p.subtotalPaise : 1}
            />
          </section>
        ))}
        {!nearest &&
          (p.feePaise ? "Extra charges " + money(p.feePaise) : "Food only")}
      </div>
    );
  return (
    <div className="comparison">
      <div className="line">
        <span>Group items · {p.participants} joined</span>
        {money(p.subtotalPaise)}
      </div>
      <div className="line">
        <span>{best ? best.code : "Coupon discount"}</span>−
        {money(discountPaise)}
      </div>
      <div className="line">
        <span>Extra charges</span>
        {p.feePaise ? "+" + money(p.feePaise) : "Not included"}
      </div>
      <div className="line sum">
        <span>Group estimate</span>
        {money(p.subtotalPaise - discountPaise + p.feePaise)}
      </div>
      {offers.length > 0 && (
        <details open>
          <summary>
            {offers.length > 1
              ? "Compare " + offers.length + " offers"
              : "Coupon terms"}
          </summary>
          {offers.map((o, i) => {
            const gap = o.minimumPaise - p.subtotalPaise;
            return (
              <div className="rule" key={i}>
                <b>
                  {o.code}
                  {selected === i ? " · Best price" : ""}
                </b>
                <p>
                  {o.percent === null
                    ? money(o.capPaise) + " off"
                    : o.percent + "% off up to " + money(o.capPaise)}{" "}
                  · Minimum {money(o.minimumPaise)}
                </p>
                <progress
                  aria-label={o.code}
                  max={o.minimumPaise || 1}
                  value={o.minimumPaise ? p.subtotalPaise : 1}
                />
                <small>
                  {gap > 0
                    ? money(gap) + " short"
                    : "Discount " +
                      money(
                        Math.min(
                          o.capPaise,
                          Math.floor(
                            (p.subtotalPaise * (o.percent ?? 100)) / 100,
                          ),
                        ),
                      )}
                </small>
              </div>
            );
          })}
        </details>
      )}
    </div>
  );
}
export function Receipt({ pool: p, cart }: { pool: Pool; cart: Basket }) {
  const split = useQuery({
    queryKey: ["split", p.id],
    queryFn: () => api<Split[]>("pools/" + p.id + "/split"),
    enabled: !!p.comparison,
  });
  const savings = p.mySavingsPaise!,
    items = cart.items.reduce((s, i) => s + i.quantity * i.unitPaise, 0);
  const discount =
    p.comparison?.discountPaise ??
    (p.couponPercent
      ? Math.min(
          p.capPaise!,
          Math.floor((p.subtotalPaise * p.couponPercent) / 100),
        )
      : 0);
  return (
    <section className="receipt">
      <h3>Original estimate · {money(p.myDuePaise!)}</h3>
      {cart.soloTotalPaise != null && p.mySavingsPaise != null && (
        <p>
          {savings === 0
            ? "Same price as ordering alone"
            : savings > 0
              ? "You save " + money(savings)
              : "You pay " + money(-savings) + " more"}{" "}
          · Solo checkout {money(cart.soloTotalPaise)}
        </p>
      )}
      {cart.items.map((item, i) => (
        <div key={i} className="line">
          {item.quantity} × {item.name}
          <span>{money(item.unitPaise * item.quantity)}</span>
        </div>
      ))}
      <div>
        <div className="line">
          Your coupon discount<span>−{money(p.myDiscountPaise!)}</span>
        </div>
        {discount > 0 && (
          <p>
            {money(items)} ÷ {money(p.subtotalPaise)} of the food bill ×{" "}
            {money(discount)} off
          </p>
        )}
      </div>
      <div>
        <div className="line">
          Your fee share<span>+{money(p.myFeePaise!)}</span>
        </div>
        <p>
          {money(p.feePaise)} split equally among {p.participants}
        </p>
      </div>
      {split.data && (
        <div className="split">
          <h3>How we split the bill</h3>
          <p>
            Discounts follow item totals. Common fees are split equally.
            Rounding is to the paisa.
          </p>
          <table>
            <thead>
              <tr>
                <th>Person</th>
                <th>Items</th>
                <th>Off</th>
                <th>Fees</th>
                <th>Due</th>
              </tr>
            </thead>
            <tbody>
              {split.data.map((s, i) => (
                <tr key={i} className={s.mine ? "mine" : ""}>
                  <th>{s.mine ? "You" : "#" + (i + 1)}</th>
                  <td>{money(s.itemsPaise)}</td>
                  <td>−{money(s.discountPaise)}</td>
                  <td>+{money(s.feePaise)}</td>
                  <td>{money(s.duePaise)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {split.isError && <p role="alert">Couldn’t load the group split.</p>}
      <p>
        Estimate only. Confirm prices and offers at checkout. If COD is
        available, one person pays the courier and the group settles separately.
      </p>
    </section>
  );
}
