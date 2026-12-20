import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { api, money } from "./api";
type Address = { id: string; label: string };
type Restaurant = {
  id: string;
  name: string;
  areaName?: string;
  offer?: string;
  availabilityStatus?: string;
};
type Dish = {
  name: string;
  price?: number;
  inStock?: number;
  hasVariants?: boolean;
  hasAddons?: boolean;
};
type Category = { items?: Dish[]; subcategories?: Category[] };
function flatten(c: Category): Dish[] {
  return [...(c.items ?? []), ...(c.subcategories?.flatMap(flatten) ?? [])];
}
export function Swiggy({
  restaurant,
  pick,
  add,
  checkout = false,
  bill,
}: {
  restaurant?: string;
  pick?: (r: Restaurant & { addressId: string }) => void;
  add?: (d: Dish) => void;
  checkout?: boolean;
  bill?: { subtotal: number; fill: (total: number, off: number) => void };
}) {
  type Check = {
    restaurant: string;
    pricing: { item_total: number; to_pay: number };
    offers?: { coupon_applied?: string; coupon_discount?: number };
    methods?: string[];
    sections?: {
      coupons?: {
        title?: string;
        subtitle?: string;
        applicable?: boolean;
        description?: string;
        terms_and_conditions?: { bullet_texts?: string[] };
      }[];
    }[];
  };
  const [check, setCheck] = useState<Check>();
  const [address, choose] = useState(""),
    [query, search] = useState(""),
    [shops, list] = useState<Restaurant[]>([]),
    [items, menu] = useState<Dish[]>([]),
    [msg, say] = useState(""),
    [busy, wait] = useState(false),
    [next, page] = useState(1);
  const status = useQuery({
    queryKey: ["swiggy"],
    queryFn: () =>
      api<{ connected: boolean; enabled?: boolean }>("swiggy/status"),
    retry: false,
  });
  const addresses = useQuery({
    queryKey: ["addresses"],
    queryFn: () => api<Address[]>("swiggy/addresses"),
    enabled: !!status.data?.connected,
    gcTime: 0,
    retry: false,
  });
  async function run(task: () => Promise<void>) {
    wait(true);
    say("");
    try {
      await task();
    } catch {
      say("Swiggy unavailable. Reconnect or enter details manually.");
    } finally {
      wait(false);
    }
  }
  if (!status.data || status.data.enabled === false) return null;
  if (!status.data.connected)
    return (
      <div className="swiggy">
        <button
          type="button"
          className="link"
          disabled={busy}
          onClick={() =>
            run(async () => {
              const { url } = await api<{ url: string }>(
                "swiggy/connect",
                "POST",
              );
              location.assign(url);
            })
          }
        >
          Connect Swiggy ↗
        </button>
        <p>
          {msg ||
            "Optional · Sign in to browse with a saved address. This leaves the form. No orders are placed."}
        </p>
      </div>
    );
  const id = address || addresses.data?.[0]?.id;
  return (
    <details className="swiggy" open={!checkout}>
      <summary>
        {checkout
          ? "Review existing Swiggy cart"
          : restaurant
            ? "Browse Swiggy menu"
            : "Find on Swiggy"}
      </summary>
      <label>
        Delivery address
        <select
          disabled={busy}
          value={id || ""}
          onChange={(e) => {
            if (pick) pick({ id: "", name: "", addressId: "" });
            choose(e.target.value);
            setCheck(undefined);
            menu([]);
            list([]);
            page(1);
          }}
        >
          {addresses.data?.map((a) => (
            <option key={a.id} value={a.id}>
              {a.label}
            </option>
          ))}
        </select>
      </label>
      {!id && (
        <p>
          {addresses.isPending
            ? "Loading addresses…"
            : "No addresses available. Try reconnecting."}
        </p>
      )}
      {checkout ? (
        <>
          <p>
            Check your own Swiggy cart for this restaurant. Verify the items and
            amounts in Swiggy. No changes or orders are sent.
          </p>
          <button
            className="link"
            type="button"
            disabled={busy || !id}
            onClick={() =>
              run(async () => {
                setCheck(undefined);
                setCheck(
                  await api<Check>("swiggy/checkout", "POST", {
                    addressId: id,
                    restaurantId: restaurant,
                    page: 1,
                  }),
                );
              })
            }
          >
            Check prices and offers
          </button>
          {check && (
            <>
              <strong>
                {check.restaurant} ·{" "}
                {money(Math.round(check.pricing.to_pay * 100))} payable
              </strong>
              <p>
                Item total {money(Math.round(check.pricing.item_total * 100))}.{" "}
                {check.offers?.coupon_applied &&
                (check.offers.coupon_discount ?? 0) > 0
                  ? check.offers.coupon_applied +
                    " saves " +
                    money(Math.round(check.offers.coupon_discount! * 100))
                  : "No confirmed coupon discount."}
              </p>
              {bill &&
                (Math.round(check.pricing.item_total * 100) ===
                bill.subtotal ? (
                  <button
                    type="button"
                    className="secondary"
                    onClick={() =>
                      bill.fill(
                        check.pricing.to_pay,
                        check.offers?.coupon_applied &&
                          (check.offers.coupon_discount ?? 0) > 0
                          ? check.offers.coupon_discount!
                          : 0,
                      )
                    }
                  >
                    Copy amounts to bill
                  </button>
                ) : (
                  <p>
                    Food totals differ. Check the items in Swiggy before
                    recording payment.
                  </p>
                ))}
              <p>
                Payment methods ·{" "}
                {check.methods?.join(", ") || "Check at checkout"}
              </p>
              <p>
                Applicable offers from Swiggy. Verify COD eligibility and
                restrictions before choosing.
              </p>
              {check.sections
                ?.flatMap((s) => s.coupons ?? [])
                .filter((c) => c.applicable)
                .map((c, i) => (
                  <details key={i}>
                    <summary>{c.title || c.subtitle || "View terms"}</summary>
                    <p>
                      {c.description}{" "}
                      {c.terms_and_conditions?.bullet_texts?.join(" ")}
                    </p>
                  </details>
                ))}
            </>
          )}
        </>
      ) : pick ? (
        <>
          <input
            aria-label="Search restaurants"
            placeholder="Restaurant or cuisine"
            onKeyDown={(e) => {
              if (e.key === "Enter") {
                e.preventDefault();
                (
                  e.currentTarget.nextElementSibling as HTMLButtonElement
                )?.click();
              }
            }}
            value={query}
            onChange={(e) => search(e.target.value)}
          />
          <button
            type="button"
            className="link"
            disabled={busy || !id || !query.trim()}
            onClick={() =>
              run(async () => {
                const results = await api<Restaurant[]>(
                  "swiggy/restaurants",
                  "POST",
                  { addressId: id, query },
                );
                list(results.filter((r) => r.id));
                if (!results.length) say("No matches nearby.");
              })
            }
          >
            Search restaurants
          </button>
          {shops.map((r) => (
            <button
              type="button"
              key={r.id}
              disabled={
                !!r.availabilityStatus && r.availabilityStatus !== "OPEN"
              }
              className="group"
              onClick={() => {
                pick({ ...r, addressId: id! });
                list([]);
                say(r.offer || "Restaurant selected");
              }}
            >
              {r.name} · {r.areaName} {r.offer}{" "}
              {r.availabilityStatus !== "OPEN" && r.availabilityStatus}
            </button>
          ))}
        </>
      ) : (
        <>
          {next > 0 && (
            <button
              type="button"
              className="link"
              disabled={!id || busy}
              onClick={() =>
                run(async () => {
                  const result = await api<{
                    categories: Category[];
                    hasMore: boolean;
                  }>("swiggy/menu", "POST", {
                    restaurantId: restaurant,
                    addressId: id,
                    page: next,
                  });
                  menu([...items, ...result.categories.flatMap(flatten)]);
                  page(result.hasMore ? next + 1 : 0);
                })
              }
            >
              {items.length ? "Load more" : "Get menu"}
            </button>
          )}
          <p>
            Check each base price before joining. Extras and variants may change
            the total.
          </p>
          {items.length > 0 && (
            <input
              aria-label="Filter dishes"
              placeholder="Search loaded dishes"
              value={query}
              onChange={(e) => search(e.target.value)}
            />
          )}
          {items
            .filter((item) =>
              item.name.toLowerCase().includes(query.trim().toLowerCase()),
            )
            .map((item, i) => (
              <button
                className="group"
                type="button"
                key={i}
                disabled={item.inStock === 0}
                onClick={() => add?.(item)}
              >
                {item.name} ·{" "}
                {item.inStock === 0
                  ? "Unavailable"
                  : item.price == null
                    ? "Enter price"
                    : money(Math.round(item.price * 100))}{" "}
                +
              </button>
            ))}
        </>
      )}
      <p role="status">{busy ? "Contacting Swiggy…" : msg}</p>
      <button
        type="button"
        className="danger"
        onClick={() =>
          run(async () => {
            await api("swiggy/connection", "DELETE");
            await status.refetch();
          })
        }
      >
        Disconnect Swiggy
      </button>
    </details>
  );
}
