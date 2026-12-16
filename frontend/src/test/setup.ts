import { cleanup } from "@testing-library/react";
import { afterEach } from "vitest";

// グローバルな afterEach が無い設定（globals: false）なので、React Testing Library の後片付けは、ここで行う
afterEach(() => cleanup());
