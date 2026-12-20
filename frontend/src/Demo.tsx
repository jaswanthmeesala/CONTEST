import { useEffect, useRef, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import {
  ArrowRight,
  Check,
  RotateCcw,
  TicketPercent,
  UsersRound,
  Store,
  CircleCheck,
} from "lucide-react";
import { api, money } from "./api";
import type { Comparison } from "./Offers";

type Share = {
  discountPaise: number;
  feePaise: number;
  duePaise: number;
  savingsPaise: number;
};
type Example = {
  selected: number[];
  items: number;
  comparison: Comparison;
  quote: {
    subtotalPaise: number;
    totalPaise: number;
    discountPaise: number;
    savingsPaise: number;
    shares: Share[];
  };
};
type Restaurant = {
  name: string;
  menu: { name: string; price: number }[];
  examples: Example[];
};

function useExamples() {
  return useQuery({
    queryKey: ["demo"],
    queryFn: () => api<Restaurant[]>("demo"),
    staleTime: Infinity,
  });
}

function example(shop: Restaurant, selected: number[], joined: boolean) {
  return shop.examples.find(
    (e) =>
      e.selected.length === selected.length &&
      selected.every((i) => e.selected.includes(i)) &&
      e.quote.shares.length === (joined ? 2 : 1),
  )!;
}

export function Walkthrough() {
  const { data } = useExamples();
  const [joined, join] = useState(false);
  const bill = data && example(data[0], [0, 1], joined).quote;
  return (
    <section className="wrap tour" id="watch">
      <div>
        <div className="eyebrow">A sample dinner for two homes</div>
        <h2>What changes when a neighbour joins?</h2>
        {bill ? (
          <>
            <p>
              You have ₹400 of food in your basket. Arjun wants a ₹180 dosa. See
              what happens to your share.
            </p>
            <div className="tour-switch">
              {["Just you", "With Arjun"].map((label, i) => (
                <button
                  key={label}
                  aria-pressed={joined === !!i}
                  onClick={() => join(!!i)}
                >
                  {label}
                </button>
              ))}
            </div>
            <div aria-live="polite">
              <h3>
                You pay {money(bill.shares[0].duePaise)}
                {joined && " · " + money(bill.shares[0].savingsPaise) + " less"}
              </h3>
              <p>
                ₹400 in food − {money(bill.shares[0].discountPaise)} discount +{" "}
                {money(bill.shares[0].feePaise)} delivery
              </p>
            </div>
          </>
        ) : (
          <p>
            Watch two neighbours combine their orders and unlock a better offer.
          </p>
        )}
      </div>
      <figure>
        <video
          controls
          playsInline
          preload="none"
          poster="/assets/walkthrough.jpg"
          aria-label="CartPool sample walkthrough"
        >
          <source src="/assets/walkthrough.mp4" type="video/mp4" />
          <track
            kind="captions"
            src="/assets/walkthrough.vtt"
            srcLang="en"
            label="English"
          />
        </video>
        <figcaption>
          1-minute walkthrough · Sample restaurant and offers
        </figcaption>
      </figure>
    </section>
  );
}

export function Demo() {
  const { data, isError, refetch } = useExamples();
  const [restaurant, pick] = useState(0),
    [selected, set] = useState([0, 1]),
    [step, advance] = useState(0);
  const heading = useRef<HTMLHeadingElement>(null);
  useEffect(() => {
    window.scrollTo(0, 0);
    heading.current?.focus({ preventScroll: true });
  }, [step, !!data]);
  function reset() {
    pick(0);
    set([0, 1]);
    advance(0);
    window.scrollTo(0, 0);
  }
  if (!data)
    return (
      <main className="welcome">
        {isError ? (
          <>
            <p>Couldn’t load the sample menu.</p>
            <button className="primary" onClick={() => refetch()}>
              Retry
            </button>
          </>
        ) : (
          "Opening the demo…"
        )}
      </main>
    );
  const shop = data[restaurant],
    joined = step > 0;
  const { items, quote, comparison } = example(shop, selected, joined);
  const [me, guest] = quote.shares;
  const title = [
    "Choose your dinner",
    "Arjun joined your order",
    "Arjun sent his share",
    "Fully settled",
  ][step];
  const note = [
    "We picked two dishes to get you started. Change them or see what happens when Arjun joins.",
    "The deadline has passed. Check both shares, then imagine paying the restaurant for the group.",
    "You covered the bill. Arjun marked his transfer as sent. Confirm it once you receive it.",
    "You and Arjun have covered the whole bill. No one owes anything.",
  ][step];
  return (
    <main className="wrap trial">
      <div className="trial-intro">
        <div className="eyebrow">Green Valley · Demo {step + 1} of 4</div>
        <h2 tabIndex={-1} ref={heading}>
          {title}
        </h2>
        <p>{note}</p>
      </div>
      <div className="trial-grid">
        <section className="trial-panel">
          {!joined ? (
            <>
              <h3>
                <Store /> Sample restaurant
              </h3>
              <div className="tour-switch">
                {data.map((r, i) => (
                  <button
                    key={r.name}
                    aria-pressed={restaurant === i}
                    onClick={() => {
                      pick(i);
                      set([0, 1]);
                    }}
                  >
                    {r.name}
                  </button>
                ))}
              </div>
              {shop.menu.map(({ name, price }, i) => {
                const checked = selected.includes(i);
                return (
                  <button
                    className="dish"
                    key={name}
                    aria-pressed={checked}
                    disabled={checked && selected.length === 1}
                    onClick={() =>
                      set(
                        checked
                          ? selected.filter((n) => n !== i)
                          : [...selected, i],
                      )
                    }
                  >
                    <span>{checked && <Check size={17} />}</span>
                    {name}
                    <b>{money(price)}</b>
                  </button>
                );
              })}
              <p className="hint">
                Keep at least one dish. Arjun will add{" "}
                {money(shop.menu[0].price)} of food.
              </p>
            </>
          ) : (
            <>
              <h3>
                <UsersRound /> {shop.name} · 2 joined
              </h3>
              {[me, guest].map((share, i) => (
                <div className="trial-person" key={i}>
                  <div className="line">
                    <span>{i ? "Arjun" : "You · Organizer"}</span>
                    <strong>{money(share.duePaise)}</strong>
                  </div>
                  <p>
                    {money(i ? quote.subtotalPaise - items : items)} food −{" "}
                    {money(share.discountPaise)} discount +{" "}
                    {money(share.feePaise)} delivery
                  </p>
                </div>
              ))}
              <p>
                The coupon is split in proportion to food costs. Delivery is
                split equally.
              </p>
              <div className="trial-saved">
                Together you save {money(quote.savingsPaise)}
              </div>
              <p className="hint">
                Compared with two separate orders using the same offers and ₹60
                delivery per order.
              </p>
            </>
          )}
        </section>
        <section className="trial-panel" aria-live="polite">
          {step < 2 ? (
            <>
              <h3>
                <TicketPercent /> Best available offer
              </h3>
              {comparison.offers.map((o, i) => {
                const gap = o.minimumPaise - quote.subtotalPaise;
                return (
                  <div className="trial-rule" key={o.code}>
                    <div className="line">
                      <span>{o.code}</span>
                      <b>
                        {gap > 0
                          ? money(gap) + " to go"
                          : i === comparison.selected
                            ? "Best · −" + money(quote.discountPaise)
                            : "Eligible"}
                      </b>
                    </div>
                    <p>
                      {o.percent
                        ? o.percent + "% off up to " + money(o.capPaise)
                        : money(o.capPaise) + " off"}{" "}
                      on {money(o.minimumPaise)}+
                    </p>
                    <progress
                      aria-label={o.code}
                      max={o.minimumPaise}
                      value={Math.min(o.minimumPaise, quote.subtotalPaise)}
                    />
                  </div>
                );
              })}
            </>
          ) : (
            <>
              <h3>
                <CircleCheck />{" "}
                {step === 2 ? "Awaiting confirmation" : "Payment confirmed"}
              </h3>
              <div className="trial-person">
                <div className="line">
                  You paid <b>{money(quote.totalPaise)}</b>
                </div>
                <div className="line">
                  Arjun {step === 2 ? "sent" : "repaid"}{" "}
                  <b>{money(guest.duePaise)}</b>
                </div>
              </div>
              <div className="line">
                Your final share <b>{money(me.duePaise)}</b>
              </div>
            </>
          )}
          <div className="trial-total">
            <div className="line">
              {joined ? "Group total" : "Your total"}{" "}
              <strong>{money(quote.totalPaise)}</strong>
            </div>
            <p>
              {money(quote.subtotalPaise)} food − {money(quote.discountPaise)}{" "}
              coupon + ₹60 delivery
            </p>
          </div>
          {step < 3 ? (
            <button className="primary" onClick={() => advance(step + 1)}>
              {
                [
                  "Simulate Arjun joining",
                  "Simulate paying " + money(quote.totalPaise),
                  "Confirm received",
                ][step]
              }
              <ArrowRight size={18} />
            </button>
          ) : (
            <button className="primary" onClick={reset}>
              <RotateCcw size={18} /> Try another order
            </button>
          )}
        </section>
      </div>
      <div className="trial-foot">
        <p>Demo only · No orders, messages or payments are sent.</p>
        <button className="link" onClick={reset}>
          <RotateCcw size={16} /> Reset demo
        </button>
      </div>
    </main>
  );
}
