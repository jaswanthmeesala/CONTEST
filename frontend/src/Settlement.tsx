import { useEffect, useState } from "react";
import { useQuery, useMutation } from "@tanstack/react-query";
import { api, cache, money, paise, type Pool } from "./api";
import { Form } from "./Form";
import { Swiggy } from "./Swiggy";

type Entry = {
  id: string;
  name: string;
  mine: boolean;
  duePaise: number;
  status: "PENDING" | "REPORTED" | "RECEIVED" | "SELF" | "ZERO";
};
type Ledger = {
  payer: string;
  organizer: boolean;
  bill: null | { totalPaise: number; discountPaise: number };
  feePaise: number | null;
  entries: Entry[];
};
const labels = {
  PENDING: "Pending",
  REPORTED: "Sent · awaiting receipt",
  RECEIVED: "Received",
  SELF: "Your share",
  ZERO: "Nothing due",
};

export function Settlement({ p, solo }: { p: Pool; solo?: number | null }) {
  const endpoint = "pools/" + p.id + "/settlement";
  const key = ["settlement", p.id];
  const state = useQuery({
    queryKey: key,
    queryFn: () => api<Ledger>(endpoint),
    refetchInterval: 5000,
  });
  const update = useMutation({
    mutationFn: (change: { id: string; action: string }) =>
      api<Ledger>(endpoint, "PATCH", change),
    onSuccess: (data) => cache.setQueryData(key, data),
  });
  const [total, setTotal] = useState(""),
    [off, setOff] = useState("");
  const fee = paise(total) + paise(off) - p.subtotalPaise;
  if (state.isError)
    return <p role="alert">Unable to load settlement. Retrying…</p>;
  const data = state.data;
  if (!data) return <p>Checking settlement…</p>;
  if (!data.bill) {
    if (!data.organizer)
      return (
        <div className="ledger">
          <h3>Awaiting the final bill</h3>
          <p>
            {data.payer} will record the amount paid. Check back before
            reimbursing them.
          </p>
        </div>
      );
    return (
      <div className="ledger">
        <h3>Record the final bill</h3>
        <p>
          After you pay for the whole order, enter the receipt amounts. This
          records a payment made outside CartPool.
        </p>
        {p.swiggyId && (
          <Swiggy
            restaurant={p.swiggyId}
            checkout
            bill={{
              subtotal: p.subtotalPaise,
              fill: (paid, discount) => {
                setTotal(String(paid));
                setOff(String(discount));
              },
            }}
          />
        )}
        <Form
          button="Record payment"
          action={async () => {
            if (fee < 0 || paise(off) > p.subtotalPaise)
              throw Error("These amounts do not match the food subtotal.");
            if (
              !confirm(
                "Record " +
                  money(paise(total)) +
                  " paid? You cannot edit this bill afterwards.",
              )
            )
              return;
            const result = await api<Ledger>(endpoint, "PUT", {
              totalPaise: paise(total),
              discountPaise: paise(off),
            });
            cache.setQueryData(key, result);
          }}
        >
          <div className="pair">
            <label>
              Total paid (₹)
              <input
                required
                type="number"
                min="0"
                step=".01"
                value={total}
                onChange={(e) => setTotal(e.target.value)}
              />
            </label>
            <label>
              Coupon off (₹)
              <input
                required
                type="number"
                min="0"
                step=".01"
                value={off}
                onChange={(e) => setOff(e.target.value)}
              />
            </label>
          </div>
          {total && off && (
            <p>
              {fee < 0
                ? "Check the totals. Fees cannot be negative."
                : "Fees from receipt: " +
                  money(fee) +
                  ". The discount follows item totals and fees split equally."}
            </p>
          )}
          <label className="check">
            <input required type="checkbox" /> I paid for the group and the food
            subtotal was {money(p.subtotalPaise)}.
          </label>
        </Form>
      </div>
    );
  }
  const outstanding = data.entries
    .filter((e) => e.status === "PENDING" || e.status === "REPORTED")
    .reduce((s, e) => s + e.duePaise, 0);
  const own = data.entries.find((e) => e.mine);
  return (
    <section className="ledger">
      <h3>
        {data.organizer ? "You paid " : data.payer + " paid "}
        {money(data.bill.totalPaise)}
      </h3>
      <p>
        {money(p.subtotalPaise)} in items − {money(data.bill.discountPaise)} off
        + {money(data.feePaise!)} fees
      </p>
      {own && <strong>Your final share · {money(own.duePaise)}</strong>}
      {own && solo != null && (
        <p>
          {own.duePaise === solo
            ? "Same as ordering alone"
            : money(Math.abs(solo - own.duePaise)) +
              (solo > own.duePaise ? " saved" : " more than ordering alone")}
        </p>
      )}
      {data.organizer && (
        <h3>
          {outstanding ? money(outstanding) + " to collect" : "Fully settled"}
        </h3>
      )}
      {data.entries
        .filter((e) => e.status !== "SELF")
        .map((e) => (
          <div className="member" key={e.id}>
            <div className="line">
              {e.mine ? "Your reimbursement" : e.name}
              <b>{money(e.duePaise)}</b>
            </div>
            <small>{labels[e.status]}</small>
            {e.status !== "ZERO" &&
              (data.organizer || e.status === "PENDING") && (
                <button
                  className="secondary"
                  disabled={update.isPending}
                  onClick={() =>
                    update.mutate({
                      id: e.id,
                      action: data.organizer
                        ? e.status === "RECEIVED"
                          ? "REOPEN"
                          : "CONFIRM"
                        : "REPORT",
                    })
                  }
                >
                  {data.organizer
                    ? e.status === "RECEIVED"
                      ? "Undo receipt"
                      : "Confirm received"
                    : "I sent my share"}
                </button>
              )}
          </div>
        ))}
      {update.isError && (
        <p role="alert">Could not save. Refresh and check the latest status.</p>
      )}
      <p>
        Money moves outside CartPool. Only the organizer can confirm a
        reimbursement.
      </p>
    </section>
  );
}

export function Advice({
  p,
  total,
  solo,
}: {
  p: Pool;
  total: number;
  solo: string;
}) {
  const [draft, set] = useState({ total, solo });
  useEffect(() => {
    const timer = setTimeout(() => set({ total, solo }), 450);
    return () => clearTimeout(timer);
  }, [total, solo]);
  const ready =
    draft.total === total &&
    draft.solo === solo &&
    total > 0 &&
    total <= 100000000 &&
    +solo >= 0;
  const q = useQuery({
    queryKey: [
      "preview",
      p.id,
      draft.total,
      draft.solo,
      p.subtotalPaise,
      p.participants,
    ],
    enabled: ready,
    gcTime: 0,
    refetchInterval: 6000,
    queryFn: () =>
      api<{ duePaise: number; savingsPaise: number | null }>(
        "pools/" + p.id + "/preview",
        "POST",
        {
          itemsPaise: draft.total,
          soloTotalPaise: draft.solo === "" ? null : paise(draft.solo),
        },
      ),
  });
  if (!ready) return null;
  if (!q.data || q.isError)
    return (
      <small>
        {q.isError
          ? "Preview unavailable. Check your totals before joining."
          : "Comparing prices…"}
      </small>
    );
  const { duePaise, savingsPaise } = q.data;
  return (
    <div
      role="status"
      className={
        savingsPaise != null && savingsPaise < 0 ? "ledger caution" : "ledger"
      }
    >
      <b>Estimated share · {money(duePaise)}</b>
      <p>
        {savingsPaise == null
          ? p.feePaise
            ? "Includes your share of fees."
            : "Extra charges aren’t included yet."
          : savingsPaise < 0
            ? "Ordering alone is " + money(-savingsPaise) + " cheaper."
            : savingsPaise === 0
              ? "No savings compared with ordering alone."
              : "You could save " + money(savingsPaise) + " by pooling."}{" "}
        This can change until closing.
      </p>
    </div>
  );
}
