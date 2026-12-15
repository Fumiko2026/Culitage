"use client";

import Link from "next/link";
import type { User } from "@/lib/types";

export function PageHeader({
  title,
  back,
  right,
}: {
  title: React.ReactNode;
  back?: string;
  right?: React.ReactNode;
}) {
  return (
    <header className="sticky top-0 z-[1000] flex items-center gap-2 border-b border-amber-100 bg-amber-50/95 px-3 py-2 backdrop-blur">
      {back && (
        <Link href={back} className="rounded-full px-2 py-1 text-lg text-stone-600 hover:bg-amber-100" aria-label="戻る">
          ←
        </Link>
      )}
      <h1 className="min-w-0 flex-1 truncate text-base font-bold text-stone-800">{title}</h1>
      {right}
    </header>
  );
}

const BUTTON = {
  primary: "bg-orange-600 text-white hover:bg-orange-700 disabled:bg-stone-300",
  secondary: "border border-stone-300 bg-white text-stone-700 hover:bg-stone-50",
  danger: "border border-red-300 bg-white text-red-600 hover:bg-red-50",
};

export function Button({
  variant = "primary",
  className = "",
  ...props
}: React.ButtonHTMLAttributes<HTMLButtonElement> & { variant?: keyof typeof BUTTON }) {
  return (
    <button
      className={`shrink-0 whitespace-nowrap rounded-xl px-4 py-2.5 text-sm font-bold transition ${BUTTON[variant]} ${className}`}
      {...props}
    />
  );
}

export function LinkButton({
  href,
  variant = "primary",
  className = "",
  children,
}: {
  href: string;
  variant?: keyof typeof BUTTON;
  className?: string;
  children: React.ReactNode;
}) {
  return (
    <Link href={href} className={`block rounded-xl px-4 py-2.5 text-center text-sm font-bold ${BUTTON[variant]} ${className}`}>
      {children}
    </Link>
  );
}

export function Card({ className = "", children }: { className?: string; children: React.ReactNode }) {
  return <section className={`rounded-2xl border border-amber-100 bg-white p-4 shadow-sm ${className}`}>{children}</section>;
}

export function Avatar({ user, size = 32 }: { user: User | undefined; size?: number }) {
  const style = { width: size, height: size, fontSize: size * 0.45 };
  if (user?.avatar) {
    // eslint-disable-next-line @next/next/no-img-element
    return <img src={user.avatar} alt="" style={style} className="shrink-0 rounded-full object-cover" />;
  }
  return (
    <span style={style} className="flex shrink-0 items-center justify-center rounded-full bg-amber-200 font-bold text-amber-800">
      {user?.displayName.slice(0, 1) ?? "?"}
    </span>
  );
}

export function Field({ label, hint, children }: { label: string; hint?: string; children: React.ReactNode }) {
  return (
    <label className="block">
      <span className="mb-1 block text-sm font-bold text-stone-700">{label}</span>
      {children}
      {hint && <span className="mt-1 block text-xs text-stone-500">{hint}</span>}
    </label>
  );
}

export const inputClass =
  "w-full rounded-xl border border-stone-300 bg-white px-3 py-2.5 text-base outline-none focus:border-orange-500 focus:ring-2 focus:ring-orange-200";

export function ErrorText({ children }: { children: React.ReactNode }) {
  if (!children) return null;
  return (
    <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
      {children}
    </p>
  );
}

export function formatDate(iso: string) {
  const d = new Date(iso);
  return `${d.getFullYear()}/${d.getMonth() + 1}/${d.getDate()}`;
}
