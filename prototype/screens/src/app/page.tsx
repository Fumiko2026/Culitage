"use client";

import { useRouter } from "next/navigation";
import { useEffect } from "react";
import { useStore } from "@/lib/mock-store";

export default function Home() {
  const { me } = useStore();
  const router = useRouter();
  useEffect(() => {
    router.replace(me ? "/brigades" : "/login");
  }, [me, router]);
  return null;
}
