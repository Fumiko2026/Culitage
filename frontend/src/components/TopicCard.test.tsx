import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import type { Topic } from "@/lib/brigades";
import { TopicCard } from "./TopicCard";

const site = { id: 1110, nameJa: "マカオ歴史地区", nameEn: "Historic Centre of Macao" };
const kenta = { id: "u2", displayName: "けんた", avatarUrl: null };
const yuto = { id: "u3", displayName: "ゆうと", avatarUrl: null };
const topic = (over: Partial<Topic> = {}): Topic => ({ site, setBy: kenta, setAt: "2026-12-10T00:00:00Z", clearedBy: null, ...over });

const href = (name: RegExp | string) => screen.getByRole("link", { name }).getAttribute("href");

// 旅団ホームのお題（FR-TEAM-06）とお題クリア（FR-TEAM-07）
describe("TopicCard", () => {
  it("お題がなければ、お題を選ぶボタン", () => {
    render(<TopicCard brigadeId="b1" topic={null} />);
    expect(screen.getByText(/まだお題がありません/)).toBeDefined();
    expect(href("🔍 お題を選ぶ")).toBe("/brigades/b1/sites");
  });

  it("お題があれば、遺産と決めた人、投稿するボタンと変えるボタン", () => {
    render(<TopicCard brigadeId="b1" topic={topic()} />);
    expect(screen.getByText("🍳 いまのお題")).toBeDefined();
    expect(href("マカオ歴史地区")).toBe("/brigades/b1/sites/1110");
    expect(screen.getByText("けんたさんが決めました")).toBeDefined();
    expect(href("📷 この料理を投稿")).toBe("/brigades/b1/sites/1110/new");
    expect(href("変える")).toBe("/brigades/b1/sites");
  });

  it("お題の遺産がある国の料理を作ろうと出す", () => {
    render(<TopicCard brigadeId="b1" topic={topic()} countryNames="中華人民共和国" />);
    expect(screen.getByText("🍳 中華人民共和国の料理を作ろう")).toBeDefined();
  });

  it("決めた人が旅団を抜けたら、名前は出さない", () => {
    render(<TopicCard brigadeId="b1" topic={topic({ setBy: null })} />);
    expect(screen.queryByText(/さんが決めました/)).toBeNull();
    expect(href("マカオ歴史地区")).toBe("/brigades/b1/sites/1110");
  });

  it("お題クリアなら、最初に作った人と料理名、次のお題を選ぶボタン", () => {
    render(
      <TopicCard
        brigadeId="b1"
        topic={topic({ clearedBy: { id: "p1", dishName: "エッグタルト", author: yuto, createdAt: "2026-12-11T00:00:00Z" } })}
      />,
    );
    expect(screen.getByText("🎉 お題クリア！")).toBeDefined();
    expect(screen.getByText("ゆうとさんが「エッグタルト」を作りました")).toBeDefined();
    expect(href("🔍 次のお題を選ぶ")).toBe("/brigades/b1/sites");
    expect(href("わたしも作る")).toBe("/brigades/b1/sites/1110/new");
  });
});
