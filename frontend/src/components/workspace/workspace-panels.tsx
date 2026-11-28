import { useEffect, useState, type ReactNode } from "react"
import { ResizableHandle, ResizablePanel, ResizablePanelGroup } from "@/components/ui/resizable"

const DESKTOP = "(min-width: 768px)"

export function WorkspacePanels({ explorer, details }: { explorer: ReactNode; details: ReactNode }) {
  const [desktop, setDesktop] = useState(() => window.matchMedia(DESKTOP).matches)

  useEffect(() => {
    const media = window.matchMedia(DESKTOP)
    const update = () => setDesktop(media.matches)
    media.addEventListener("change", update)
    return () => media.removeEventListener("change", update)
  }, [])

  if (!desktop) {
    return (
      <div className="min-w-0 divide-y">
        <div className="max-h-[72svh]">{explorer}</div>
        {details}
      </div>
    )
  }

  return (
    <ResizablePanelGroup
      orientation="horizontal"
      className="h-auto! min-h-0 flex-1"
    >
      <ResizablePanel
        id="explorer"
        defaultSize="28%"
        minSize="20%"
        maxSize="45%"
      >
        {explorer}
      </ResizablePanel>
      <ResizableHandle withHandle aria-label="Redimensionner les panneaux" />
      <ResizablePanel id="editor" defaultSize="72%" minSize="45%">
        {details}
      </ResizablePanel>
    </ResizablePanelGroup>
  )
}
