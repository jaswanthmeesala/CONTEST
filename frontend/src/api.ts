import { QueryClient } from "@tanstack/react-query";
export const cache = new QueryClient({
  defaultOptions: { queries: { retry: false, refetchOnWindowFocus: true } },
});
export type User = { id: string; displayName: string; email: string };
export type Group = { id: string; name: string; owner: boolean };
export type Pool = {
  organizer?: boolean;
  comparison?: import("./Offers").Comparison;
  swiggyId?: string;
  id: string;
  restaurant: string;
  deadline: string;
  status: "OPEN" | "LOCKED" | "EXPIRED";
  feePaise: number;
  participants: number;
  subtotalPaise: number;
  joined: boolean;
  myDuePaise: number | null;
  mySavingsPaise: number | null;
  myFeePaise: number | null;
  myDiscountPaise: number | null;
  couponPercent: number | null;
  minimumPaise: number | null;
  capPaise: number | null;
};
export type Basket = {
  soloTotalPaise: number | null;
  items: { name: string; unitPaise: number; quantity: number }[];
};
export const money = (v: number) =>
  "₹" + (v / 100).toLocaleString("en-IN", { maximumFractionDigits: 2 });
export const paise = (s: string) => Math.round(Number(s) * 100);
export async function api<T = void>(
  path: string,
  method = "GET",
  data?: unknown,
): Promise<T> {
  const headers: Record<string, string> = {};
  if (method !== "GET") {
    const csrf = await api<{ token: string; headerName: string }>("auth/csrf");
    headers[csrf.headerName] = csrf.token;
    headers["Content-Type"] =
      data instanceof URLSearchParams
        ? "application/x-www-form-urlencoded"
        : "application/json";
  }
  const res = await fetch("/api/" + path, {
    method,
    headers,
    body: data instanceof URLSearchParams ? data : JSON.stringify(data),
  });
  if (res.status === 401 && path === "auth/me") return null as T;
  if (!res.ok) {
    if (res.status === 401 && path !== "auth/login") {
      endSession();
    }
    if (path.startsWith("auth/google") && res.status === 409)
      throw Error(
        path.endsWith("/link")
          ? "Choose the Google account matching your CartPool email."
          : "Already registered? Log in with your password, then link Google in My account.",
      );
    if (path.startsWith("auth/google") && res.status === 422)
      throw Error(
        "Google could not verify this sign-in. Reopen the form and try again.",
      );
    const message: Record<number, string> = {
      400: "Check your entries, including the closing time and amounts.",
      401: "Incorrect email or password.",
      403: "Session expired. Refresh and retry.",
      404:
        path === "communities/join"
          ? "This code is invalid, expired or already used."
          : "This resource is unavailable.",
      409:
        path === "auth/register"
          ? "This email is already registered. Try signing in."
          : path === "communities/join"
            ? "You already belong to this community."
            : "This order has closed or reached capacity.",
    };
    throw Error(
      message[res.status] || "Cannot reach CartPool. Try again shortly.",
    );
  }
  return res.status === 204 ||
    path === "swiggy/connection" ||
    (res.status === 201 && path === "auth/register")
    ? (undefined as T)
    : res.json();
}

export function endSession() {
  cache.setQueryData(["me"], null);
  cache.removeQueries({ predicate: (q) => q.queryKey[0] !== "me" });
}
