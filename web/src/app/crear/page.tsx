import type { Metadata } from "next";
import { Editor } from "@/components/editor/Editor";
import type { EditorTab } from "@/components/editor/PublishStep";
import "./editor.css";

export const metadata: Metadata = {
  title: "Crear coreografía",
  description: "Marca el tiempo de una canción de YouTube y dibuja los pasos vistos desde arriba.",
};

const TABS: Record<string, EditorTab> = { cancion: "song", tiempo: "timing", pasos: "steps", publicar: "publish" };

export default async function CreatePage({ searchParams }: { searchParams: Promise<{ paso?: string }> }) {
  const { paso } = await searchParams;
  const tab = (paso && TABS[paso]) || "song";
  return <Editor initialTab={tab} />;
}
