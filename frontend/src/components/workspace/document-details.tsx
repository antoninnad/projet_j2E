import { useRef, useState } from "react"
import { FileText, Folder, Shield, Star, UserPlus } from "lucide-react"
import { NodeActivitySection } from "@/components/activity/activity-feed-panel"
import { Badge } from "@/components/ui/badge"
import { Button } from "@/components/ui/button"
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card"
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog"
import { Cluster, IconTile, Stack } from "@/components/ui/layout"
import { Table, TableBody, TableCell, TableRow } from "@/components/ui/table"
import type { Api } from "@/lib/api"
import { cn, formatFileSize } from "@/lib/utils"
import type { DocumentNode, NodePermissions } from "@/types/api"
import { FilePreview, type FileEditing } from "./file-preview"
import type { NodeAction } from "./node-action-dialog"
import { SharingPanel, type SharingAction } from "./sharing-panel"

const ACTIONS: Record<keyof NodePermissions, string> = {
  view: "Consulter",
  modify: "Modifier",
  delete: "Supprimer",
  manage: "Gérer le partage",
  createChild: "Créer dans ce dossier",
}

const SHARING_LABELS = {
  contributor: "Ajouter un contributeur",
  threshold: "Modifier le niveau d'accès",
}

export function DocumentDetails({ node, client, editing, favoriteBusy, onToggleFavorite, onNodeAction, onSharingChanged }: {
  node: DocumentNode
  client: Api
  editing: FileEditing
  favoriteBusy: boolean
  onToggleFavorite: () => void
  onNodeAction: (kind: NodeAction["kind"]) => void
  onSharingChanged?: () => void
}) {
  const [sharing, setSharing] = useState<{ id: number; action: SharingAction }>()
  const trigger = useRef<HTMLButtonElement>(null)
  const heading = useRef<HTMLHeadingElement>(null)
  const { owner, permissions } = node
  const file = node.kind === "file"
  const Icon = file ? FileText : Folder
  const favoriteLabel = node.favorite ? "Retirer des favoris" : "Ajouter aux favoris"
  const sharingAction = sharing?.id === node.id ? sharing.action : undefined

  function openSharing(action: SharingAction, button: HTMLButtonElement) {
    trigger.current = button
    setSharing({ id: node.id, action })
  }

  const metadata = [
    ["Département", node.departmentName],
    ["Propriétaire", [owner.firstName, owner.lastName].filter(Boolean).join(" ")],
    [
      "Dernière mise à jour",
      new Intl.DateTimeFormat("fr-FR").format(new Date(node.updatedAt ?? node.createdAt)),
    ],
    ...(file || node.parentId != null
      ? [["Niveau d'accès minimum", String(node.minAccessLevel)]]
      : []),
    ...(file
      ? [
          ["Type", node.contentType],
          ["Taille", formatFileSize(node.size)],
        ]
      : []),
  ]

  return (
    <Stack gap="lg">
      <Cluster gap="md" wrap={false}>
        <IconTile tone={file ? "file" : "folder"}>
          <Icon aria-hidden="true" />
        </IconTile>
        <h2 ref={heading} tabIndex={-1} className="min-w-0 flex-1 break-all text-lg font-semibold">{node.name}</h2>
        {permissions.view && (
          <Button
            type="button"
            variant="outline"
            size="icon-sm"
            aria-label={favoriteLabel}
            aria-pressed={node.favorite}
            title={favoriteLabel}
            aria-disabled={favoriteBusy}
            className="aria-disabled:opacity-50"
            onClick={onToggleFavorite}
          >
            <Star aria-hidden="true" className={cn(node.favorite && "fill-warning text-warning")} />
          </Button>
        )}
      </Cluster>

      <Table>
        <TableBody>
          {metadata
            .filter(([, value]) => value)
            .map(([label, value]) => (
              <TableRow key={label}>
                <TableCell className="w-44 text-xs text-muted-foreground">{label}</TableCell>
                <TableCell className="break-all text-sm font-medium">{value}</TableCell>
              </TableRow>
            ))}
        </TableBody>
      </Table>

      {file && permissions.view && (
        <FilePreview
          key={`${node.id}:${node.version}`}
          file={node}
          client={client}
          editing={permissions.modify ? editing : undefined}
        />
      )}

      {(file ? permissions.delete : node.parentId != null && (permissions.modify || permissions.delete)) && (
        <Cluster gap="sm">
          {!file && permissions.modify && (
            <Button type="button" size="sm" variant="outline" onClick={() => onNodeAction("rename")}>
              Renommer le dossier
            </Button>
          )}
          {permissions.delete && (
            <>
              <Button type="button" size="sm" variant="outline" onClick={() => onNodeAction("move")}>
                Déplacer le {file ? "fichier" : "dossier"}
              </Button>
              <Button type="button" size="sm" variant="destructive" onClick={() => onNodeAction("delete")}>
                Supprimer le {file ? "fichier" : "dossier"}
              </Button>
            </>
          )}
        </Cluster>
      )}

      {(file || node.parentId != null) && permissions.manage && (
        <Cluster gap="sm">
          <Button type="button" size="sm" variant="outline" onClick={event => openSharing("contributor", event.currentTarget)}>
            <UserPlus aria-hidden="true" /> {SHARING_LABELS.contributor}
          </Button>
          <Button type="button" size="sm" variant="outline" onClick={event => openSharing("threshold", event.currentTarget)}>
            <Shield aria-hidden="true" /> {SHARING_LABELS.threshold}
          </Button>
        </Cluster>
      )}

      {sharingAction && (
        <Dialog open onOpenChange={open => { if (!open) setSharing(undefined) }}>
          <DialogContent
            className="max-h-[calc(100dvh-2rem)] overflow-y-auto"
            onCloseAutoFocus={event => {
              event.preventDefault()
              const target = trigger.current?.isConnected ? trigger.current : heading.current
              target?.focus({ preventScroll: true })
            }}
          >
            <DialogHeader>
              <DialogTitle>{SHARING_LABELS[sharingAction]}</DialogTitle>
              <DialogDescription className="break-all">{node.name}</DialogDescription>
            </DialogHeader>
            <SharingPanel
              nodeId={String(node.id)}
              nodeName={node.name}
              client={client}
              action={sharingAction}
              onChanged={onSharingChanged}
            />
          </DialogContent>
        </Dialog>
      )}

      <Card className="py-4">
        <CardHeader>
          <CardTitle className="text-sm">
            <h3>Actions autorisées</h3>
          </CardTitle>
        </CardHeader>
        <CardContent>
          <ul aria-label="Actions autorisées" className="flex flex-wrap gap-2">
            {(Object.keys(ACTIONS) as (keyof NodePermissions)[])
              .filter((action) => permissions[action])
              .map((action) => (
                <li key={action}>
                  <Badge variant={action === "manage" ? "brand" : "secondary"}>
                    {ACTIONS[action]}
                  </Badge>
                </li>
              ))}
          </ul>
        </CardContent>
      </Card>

      {permissions.view && <NodeActivitySection key={node.id} nodeId={node.id} client={client} />}
    </Stack>
  )
}
