import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { LockKeyhole, Plus, Trash2 } from "lucide-react";
import { api, money, paise, type Pool, type Basket } from "./api";
import { Swiggy } from "./Swiggy";
import { OfferFields, Offer, Receipt } from "./Offers";
export { Offer } from "./Offers";
import { Form } from "./Form";
import { Settlement, Advice } from "./Settlement";

const localTime = (n: number) => {
  const d = new Date(n);
  return new Date(n - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
};
const amount = {
  type: "number",
  required: true,
  step: "0.01",
  max: 1000000,
  min: 0,
};
export function CreatePool({
  path,
  done,
}: {
  path: string;
  done: (id: string) => Promise<void>;
}) {
  const [shop, select] = useState<{
    id: string;
    name: string;
    addressId: string;
    offer?: string;
  }>({ id: "", name: "", addressId: "" });
  const [deadline, schedule] = useState(() => localTime(Date.now() + 1800000));
  const [fees, setFees] = useState("");
  const coupons = useQuery({
    queryKey: ["coupons", shop.id, shop.addressId],
    enabled: !!shop.id && !!shop.addressId,
    queryFn: () =>
      api<
        {
          label: string;
          terms: string;
          applicable?: boolean | null;
          rule: import("./Offers").Rule | null;
        }[]
      >("swiggy/coupons", "POST", {
        restaurantId: shop.id,
        addressId: shop.addressId,
        page: 1,
      }),
    refetchOnWindowFocus: false,
    gcTime: 0,
  });
  const demo = shop.name === "Demo · Dosa House" && !shop.id;
  const cards = demo
    ? [
        {
          label: "DEMO100",
          terms: "Flat ₹100 off above ₹349",
          rule: {
            code: "DEMO100",
            percent: null,
            minimumPaise: 34900,
            capPaise: 10000,
          },
          applicable: true,
        },
        {
          label: "DEMO25",
          terms: "25% off up to ₹200 above ₹500",
          rule: {
            code: "DEMO25",
            percent: 25,
            minimumPaise: 50000,
            capPaise: 20000,
          },
          applicable: true,
        },
      ]
    : (coupons.data ?? []);
  return (
    <>
      <h2>Start an order</h2>
      <p>
        One restaurant, one checkout. At closing time we calculate the split.
        Your group still places the order.
      </p>
      <Form
        button="Start group order"
        action={async (data) => {
          if (shop.id && coupons.isPending)
            throw Error("Still checking Swiggy offers. Try again in a moment.");
          const get = (key: string) => String(data.get(key));
          const imported = cards.flatMap((c, i) =>
            c.rule && data.has("swiggy" + i) ? [c.rule] : [],
          );
          if (
            imported.length +
              Array.from(data.keys()).filter((k) => /^code[0-9]+$/.test(k))
                .length >
            20
          )
            throw Error("Choose up to 20 offers for this order.");
          const result = await api<{ id: string }>(path + "/pools", "POST", {
            restaurant: get("name").trim(),
            deadline: new Date(get("deadline")).toISOString(),
            feePaise: paise(get("fees")),
            swiggyId: shop.id || null,
            offers: [
              ...imported,
              ...Array.from(data.keys())
                .filter((k) => /^code[0-9]+$/.test(k))
                .map((key, i) => ({
                  code: get(key).trim() || "Offer " + (i + 1),
                  percent: data.has("percent" + i)
                    ? Number(get("percent" + i))
                    : null,
                  minimumPaise: paise(get("min" + i)),
                  capPaise: paise(get("cap" + i)),
                })),
            ],
          });
          await done(result.id);
        }}
      >
        <Swiggy pick={select} />
        {!shop.name && (
          <button
            type="button"
            className="link"
            onClick={() =>
              select({ id: "", name: "Demo · Dosa House", addressId: "" })
            }
          >
            Try a sample restaurant with two offers
          </button>
        )}
        <label>
          Restaurant
          <input
            required
            name="name"
            value={shop.name}
            onChange={(e) =>
              select({ id: "", name: e.target.value, addressId: "" })
            }
            maxLength={120}
            placeholder="e.g. Dosa House"
          />
        </label>
        <label>
          Last time to add items
          <input
            type="datetime-local"
            required
            name="deadline"
            min={localTime(Date.now())}
            value={deadline}
            onChange={(e) => schedule(e.target.value)}
          />
        </label>
        <div className="row times">
          {[15, 30, 60].map((minutes) => (
            <button
              type="button"
              className="secondary small"
              key={minutes}
              onClick={() => schedule(localTime(Date.now() + minutes * 60000))}
            >
              In {minutes} min
            </button>
          ))}
        </div>
        <details className="optional">
          <summary>
            {fees
              ? "Extra charges · ₹" + fees
              : "Add delivery or platform charges (optional)"}
          </summary>
          <label>
            Extra charges for everyone combined (₹)
            <input
              {...amount}
              required={false}
              name="fees"
              placeholder="Skip if unknown"
              value={fees}
              onChange={(e) => setFees(e.target.value)}
            />
          </label>
          <p>
            Leave out food prices. We split this equally, so ₹60 adds ₹20 each
            for 3 people. Skip it to estimate food only. The final bill includes
            actual charges.
          </p>
        </details>
        {(shop.id || demo) && (
          <section className="coupons" key={shop.id + ":" + shop.addressId}>
            <h3>{demo ? "Sample offers" : "Swiggy offers"}</h3>
            {!demo && !coupons.isPending && (
              <>
                {shop.offer && !cards.length && (
                  <p>
                    Restaurant listing · {shop.offer}. Check the full terms
                    before adding this offer.
                  </p>
                )}
                <button
                  type="button"
                  className="link"
                  disabled={coupons.isFetching}
                  onClick={() => coupons.refetch()}
                >
                  {coupons.isFetching ? "Checking…" : "Refresh offers"}
                </button>
              </>
            )}
            {!demo && coupons.isPending ? (
              <p role="status">Finding offers…</p>
            ) : !demo && coupons.isError && !cards.length ? (
              <p>
                Offers unavailable.{" "}
                <button
                  type="button"
                  className="link"
                  onClick={() => coupons.refetch()}
                >
                  Try again
                </button>{" "}
                or continue without them.
              </p>
            ) : !cards.length ? (
              <p>
                Swiggy returned no cash-on-delivery coupons. Offers can depend
                on your cart. Add an item from this restaurant in Swiggy at the
                same address, then refresh here. You can also paste an offer
                below.
              </p>
            ) : (
              <>
                <p>
                  Checked offers count towards the estimate. Confirm
                  restrictions in Swiggy before paying.
                </p>
                {cards.map((c, i) => (
                  <div
                    className="rule"
                    key={c.label + c.terms + i + String(c.applicable)}
                  >
                    {c.rule ? (
                      <label className="check">
                        <input
                          type="checkbox"
                          defaultChecked={
                            c.applicable !== false &&
                            cards
                              .slice(0, i)
                              .filter((x) => x.rule && x.applicable !== false)
                              .length < 20
                          }
                          name={"swiggy" + i}
                        />
                        {c.label} ·{" "}
                        {c.rule.percent ? c.rule.percent + "% off up to " : ""}
                        {money(c.rule.capPaise)}
                        {!c.rule.percent && " off"} on{" "}
                        {money(c.rule.minimumPaise)}+
                      </label>
                    ) : (
                      <b>{c.label} · Check terms in Swiggy</b>
                    )}
                    {c.applicable === false && (
                      <p>
                        Unavailable for your current Swiggy cart. Leave
                        unchecked until verified.
                      </p>
                    )}
                    <details>
                      <summary>
                        {c.rule ? "View terms" : "Excluded from estimate"}
                      </summary>
                      <p>{c.terms}</p>
                    </details>
                  </div>
                ))}
              </>
            )}
          </section>
        )}
        <OfferFields key={shop.id} />
      </Form>
    </>
  );
}
type Field = { name: string; price: string; qty: string };
const empty = () => ({ name: "", price: "", qty: "1" });
function Edit({
  data,
  pool,
  done,
}: {
  data?: Basket;
  pool: Pool;
  done: () => Promise<void>;
}) {
  const [items, set] = useState<Field[]>(
    () =>
      data?.items.map((i) => ({
        name: i.name,
        price: String(i.unitPaise / 100),
        qty: String(i.quantity),
      })) ?? [empty()],
  );
  const path = "pools/" + pool.id + "/cart";
  const [solo, setSolo] = useState(
    data?.soloTotalPaise != null ? String(data.soloTotalPaise / 100) : "",
  );
  const total = items.reduce(
    (sum, i) => sum + paise(i.price) * Number(i.qty),
    0,
  );
  return (
    <Form
      button={data ? "Save changes" : "Join order"}
      action={async () => {
        if (total > 100000000) throw Error("Your cart exceeds ₹10,00,000.");
        await api(path, "PUT", {
          soloTotalPaise: solo === "" ? null : paise(solo),
          items: items.map((i) => ({
            name: i.name.trim(),
            quantity: Number(i.qty),
            unitPaise: paise(i.price),
          })),
        });
        await done();
      }}
    >
      <small>
        <LockKeyhole size={15} /> Item names stay private. After closing,
        participants see anonymous totals. The organizer sees your name and
        amount for reimbursement.
      </small>
      {!pool.swiggyId && pool.restaurant === "Demo · Dosa House" && (
        <div className="row times">
          {[
            ["Masala dosa", 180],
            ["Paneer dosa", 220],
            ["Filter coffee", 60],
          ].map(([name, price]) => (
            <button
              key={name}
              type="button"
              className="secondary"
              disabled={items.length >= 50}
              onClick={() =>
                set([
                  ...items.filter((i) => i.name || i.price),
                  { name: String(name), price: String(price), qty: "1" },
                ])
              }
            >
              {name} · ₹{price} +
            </button>
          ))}
        </div>
      )}
      {pool.swiggyId && (
        <Swiggy
          restaurant={pool.swiggyId}
          add={(dish) =>
            set((old) => {
              const existing = old.find(
                (i) =>
                  i.name === dish.name &&
                  dish.price != null &&
                  i.price === String(dish.price) &&
                  Number(i.qty) < 100,
              );
              if (existing)
                return old.map((i) =>
                  i === existing ? { ...i, qty: String(Number(i.qty) + 1) } : i,
                );
              return [
                ...old.filter((i) => i.name || i.price),
                {
                  name: dish.name,
                  price: dish.price == null ? "" : String(dish.price),
                  qty: "1",
                },
              ].slice(0, 50);
            })
          }
        />
      )}
      {items.map((item, i) => {
        const update = (field: keyof Field, v: string) =>
          set(items.map((old, j) => (i === j ? { ...old, [field]: v } : old)));
        return (
          <div className="item" key={i}>
            <label>
              Item
              <input
                required
                maxLength={120}
                value={item.name}
                onChange={(e) => update("name", e.target.value)}
                placeholder="Dosa"
              />
            </label>
            <label>
              Price (₹)
              <input
                {...amount}
                min={0.01}
                value={item.price}
                onChange={(e) => update("price", e.target.value)}
              />
            </label>
            <label>
              Qty
              <input
                required
                type="number"
                min={1}
                max={100}
                value={item.qty}
                onChange={(e) => update("qty", e.target.value)}
              />
            </label>
            <button
              type="button"
              className="icon"
              aria-label="Remove item"
              disabled={items.length === 1}
              onClick={() => set(items.filter((_, j) => j !== i))}
            >
              <Trash2 size={17} />
            </button>
          </div>
        );
      })}
      <div className="line">
        <button
          className="link"
          type="button"
          disabled={items.length >= 50}
          onClick={() => set([...items, empty()])}
        >
          <Plus size={16} /> Add item
        </button>
        {money(total)}
      </div>
      <details className="optional" open={data?.soloTotalPaise != null}>
        <summary>Compare with ordering alone (optional)</summary>
        <label>
          Your checkout total for just your items (₹)
          <input
            {...amount}
            required={false}
            name="solo"
            placeholder="e.g. 250"
            value={solo}
            onChange={(e) => setSolo(e.target.value)}
          />
        </label>
        <p>
          Use the final price after fees and discounts for a separate order.
          This only measures savings. It never changes your share.
        </p>
      </details>
      {pool.organizer !== undefined && (
        <Advice p={pool} total={total} solo={solo} />
      )}
      {data && (
        <button
          type="button"
          className="danger"
          onClick={async () => {
            if (confirm("Leave this order and remove your items?")) {
              try {
                await api(path, "DELETE");
                await done();
              } catch (err) {
                alert((err as Error).message);
              }
            }
          }}
        >
          Leave order
        </button>
      )}
    </Form>
  );
}
export function PoolEditor({
  pool: p,
  now,
  done,
}: {
  pool: Pool;
  now: number;
  done: () => Promise<void>;
}) {
  const cart = useQuery({
    queryKey: ["cart", p.id],
    queryFn: () => api<Basket>("pools/" + p.id + "/cart"),
    enabled: p.joined,
    gcTime: 0,
  });
  const remaining = Math.ceil((Date.parse(p.deadline) - now) / 1000);
  return (
    <>
      <h2>{p.restaurant}</h2>

      <p>
        {p.status === "OPEN" ? "Closes" : "Closed"}{" "}
        {new Date(p.deadline).toLocaleString("en-IN", {
          dateStyle: "medium",
          timeStyle: "short",
        })}
      </p>
      <Offer pool={p} detail />
      {p.status === "LOCKED" &&
        p.organizer !== undefined &&
        (p.joined || p.organizer) && (
          <Settlement p={p} solo={cart.data?.soloTotalPaise} />
        )}
      {p.joined && cart.isError ? (
        <p role="alert">Unable to load your cart.</p>
      ) : p.joined && !cart.data ? (
        <p>Loading your cart…</p>
      ) : p.status === "OPEN" ? (
        remaining > 0 ? (
          <Edit pool={p} data={cart.data} done={done} />
        ) : (
          <p>Closing order…</p>
        )
      ) : p.myDuePaise != null && cart.data ? (
        <Receipt pool={p} cart={cart.data} />
      ) : (
        <p>This order is closed. You have no share to pay.</p>
      )}
    </>
  );
}
