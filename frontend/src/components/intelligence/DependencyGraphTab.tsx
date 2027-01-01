import React, { useMemo, useState } from 'react';
import {
  ReactFlow,
  Background,
  Controls,
  MiniMap,
  type Node,
  type Edge,
  MarkerType,
  Handle,
  Position,
} from '@xyflow/react';
import '@xyflow/react/dist/style.css';
import { X, Globe, Server, FileCode2, AlertOctagon } from 'lucide-react';
import type { DependencyGraphDto, GraphNodeData } from '../../types/api';

function SpotNode({ data }: { data: GraphNodeData }) {
  const borderColor =
    data.status === 'FAILED'
      ? 'border-[#D95D39] ring-2 ring-[#D95D39]/25'
      : data.status === 'SLOW'
      ? 'border-amber-500 ring-2 ring-amber-400/20'
      : 'border-emerald-600 ring-2 ring-emerald-500/15';

  const badgeBg =
    data.status === 'FAILED'
      ? 'bg-red-50 text-red-700'
      : data.status === 'SLOW'
      ? 'bg-amber-50 text-amber-800'
      : 'bg-emerald-50 text-emerald-700';

  const Icon =
    data.kind === 'PAGE'
      ? Globe
      : data.kind === 'API'
      ? Server
      : data.kind === 'ERROR'
      ? AlertOctagon
      : FileCode2;

  return (
    <div
      className={`min-w-[180px] max-w-[230px] rounded-xl border-2 bg-surface px-3 py-2.5 shadow-warm transition hover:shadow-warm-md ${borderColor}`}
    >
      <Handle type="target" position={Position.Left} className="!h-2 !w-2 !bg-ink-subtle" />
      <div className="flex items-center justify-between gap-2">
        <span className="inline-flex items-center gap-1 text-[10px] font-bold uppercase tracking-wider text-ink-subtle">
          <Icon className="h-3 w-3" />
          {data.kind}
        </span>
        <span className={`rounded px-1.5 py-0.5 text-[9px] font-bold ${badgeBg}`}>
          {data.httpStatus ? `HTTP ${data.httpStatus}` : data.status}
        </span>
      </div>
      <div className="mt-1 truncate font-mono text-xs font-semibold text-ink" title={data.label}>
        {data.label}
      </div>
      {data.latencyMs != null && (
        <div className="mt-0.5 font-mono text-[10px] text-ink-subtle">{data.latencyMs} ms</div>
      )}
      <Handle type="source" position={Position.Right} className="!h-2 !w-2 !bg-ink-subtle" />
    </div>
  );
}

const nodeTypes = { spotNode: SpotNode };

export function DependencyGraphTab({ graph }: { graph: DependencyGraphDto | null }) {
  const [selected, setSelected] = useState<GraphNodeData | null>(null);

  const { flowNodes, flowEdges } = useMemo(() => {
    if (!graph || graph.nodes.length === 0) {
      return { flowNodes: [] as Node[], flowEdges: [] as Edge[] };
    }

    // Layered left-to-right columns: PAGE -> API / RESOURCE -> ERROR
    const cols: Record<string, GraphNodeData[]> = {
      PAGE: [],
      API: [],
      RESOURCE: [],
      ERROR: [],
    };
    for (const n of graph.nodes) {
      (cols[n.kind] || cols.RESOURCE).push(n);
    }

    const xByCol: Record<string, number> = {
      PAGE: 30,
      API: 330,
      RESOURCE: 330,
      ERROR: 660,
    };

    const placed: Node[] = [];
    const placeList = (items: GraphNodeData[], x: number, startY: number) => {
      items.forEach((n, idx) => {
        placed.push({
          id: n.id,
          type: 'spotNode',
          position: { x, y: startY + idx * 105 },
          data: n as unknown as Record<string, unknown>,
        });
      });
    };

    placeList(cols.PAGE, xByCol.PAGE, 40);
    placeList(cols.API, xByCol.API, 40);
    placeList(cols.RESOURCE, xByCol.RESOURCE, 40 + cols.API.length * 105 + (cols.API.length > 0 ? 40 : 0));
    placeList(cols.ERROR, xByCol.ERROR, 40);

    const edges: Edge[] = graph.edges.map((e) => {
      const color =
        e.status === 'FAILED' ? '#D95D39' : e.status === 'SLOW' ? '#D97706' : '#16A34A';
      return {
        id: e.id,
        source: e.source,
        target: e.target,
        label: e.relation,
        animated: e.animated || e.status === 'FAILED',
        style: { stroke: color, strokeWidth: e.status === 'FAILED' ? 2.5 : 1.5 },
        labelStyle: { fontSize: 9, fill: '#5C524A', fontWeight: 600 },
        labelBgStyle: { fill: '#FAF7F2', fillOpacity: 0.9 },
        markerEnd: { type: MarkerType.ArrowClosed, color },
      };
    });

    return { flowNodes: placed, flowEdges: edges };
  }, [graph]);

  if (!graph || graph.nodes.length === 0) {
    return (
      <div className="card p-12 text-center text-sm text-ink-muted">
        No dependency graph recorded for this scan yet. Run a new scan to map pages, APIs, resources, and errors.
      </div>
    );
  }

  return (
    <div className="space-y-4">
      {/* Legend & Summary */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap gap-2 text-xs">
          <span className="rounded-lg border border-sand bg-surface px-2.5 py-1 font-medium text-ink">
            Pages: <strong className="font-mono">{graph.pageCount}</strong>
          </span>
          <span className="rounded-lg border border-sand bg-surface px-2.5 py-1 font-medium text-ink">
            APIs: <strong className="font-mono">{graph.apiCount}</strong>
          </span>
          <span className="rounded-lg border border-sand bg-surface px-2.5 py-1 font-medium text-ink">
            Resources: <strong className="font-mono">{graph.resourceCount}</strong>
          </span>
          <span className="rounded-lg border border-red-200 bg-red-50 px-2.5 py-1 font-medium text-red-700">
            Errors: <strong className="font-mono">{graph.errorNodeCount}</strong>
          </span>
        </div>

        <div className="flex items-center gap-3 text-xs text-ink-muted">
          <span className="inline-flex items-center gap-1.5">
            <span className="h-2.5 w-2.5 rounded-full bg-emerald-600" /> Healthy
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="h-2.5 w-2.5 rounded-full bg-amber-500" /> Slow
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="h-2.5 w-2.5 rounded-full bg-terracotta" /> Failed
          </span>
        </div>
      </div>

      {/* Canvas + Side Drawer */}
      <div className="relative flex gap-4">
        <div className="card h-[560px] flex-1 overflow-hidden bg-canvas">
          <ReactFlow
            nodes={flowNodes}
            edges={flowEdges}
            nodeTypes={nodeTypes}
            fitView
            onNodeClick={(_evt, node) => setSelected(node.data as unknown as GraphNodeData)}
          >
            <Background color="#D9CEC1" gap={20} />
            <Controls />
            <MiniMap
              nodeColor={(n) => {
                const s = (n.data as unknown as GraphNodeData)?.status;
                if (s === 'FAILED') return '#D95D39';
                if (s === 'SLOW') return '#D97706';
                return '#16A34A';
              }}
              style={{ backgroundColor: '#FAF7F2', border: '1px solid #E8DFD5' }}
            />
          </ReactFlow>
        </div>

        {selected && (
          <aside className="card flex h-[560px] w-80 shrink-0 flex-col p-4">
            <div className="flex items-start justify-between gap-2 border-b border-sand pb-3">
              <div className="min-w-0">
                <div className="text-[10px] font-bold uppercase tracking-wider text-ink-subtle">
                  {selected.kind} · {selected.status}
                </div>
                <div className="mt-0.5 break-all font-mono text-sm font-bold text-ink">
                  {selected.label}
                </div>
              </div>
              <button
                type="button"
                onClick={() => setSelected(null)}
                className="rounded-lg p-1 text-ink-subtle hover:bg-elevated hover:text-ink"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="mt-3 space-y-3 overflow-y-auto text-xs">
              <div>
                <div className="text-[10px] font-semibold uppercase tracking-wider text-ink-subtle">Target / Detail</div>
                <div className="mt-1 break-all font-mono text-ink-muted">{selected.detail}</div>
              </div>

              {(selected.latencyMs != null || selected.httpStatus != null) && (
                <div className="grid grid-cols-2 gap-2">
                  <div className="rounded-lg bg-elevated p-2.5">
                    <div className="text-[10px] text-ink-subtle">Latency</div>
                    <div className="font-mono font-bold text-ink">
                      {selected.latencyMs != null ? `${selected.latencyMs} ms` : '--'}
                    </div>
                  </div>
                  <div className="rounded-lg bg-elevated p-2.5">
                    <div className="text-[10px] text-ink-subtle">HTTP Status</div>
                    <div className="font-mono font-bold text-ink">{selected.httpStatus ?? '--'}</div>
                  </div>
                </div>
              )}

              <div>
                <div className="text-[10px] font-semibold uppercase tracking-wider text-ink-subtle">
                  Captured Logs ({selected.logs?.length || 0})
                </div>
                <div className="mt-1.5 space-y-1.5">
                  {selected.logs && selected.logs.length > 0 ? (
                    selected.logs.map((logLine, i) => (
                      <pre
                        key={i}
                        className="whitespace-pre-wrap break-all rounded-lg border border-sand bg-canvas p-2.5 font-mono text-[11px] text-ink"
                      >
                        {logLine}
                      </pre>
                    ))
                  ) : (
                    <div className="text-ink-subtle">No error logs attached to this node.</div>
                  )}
                </div>
              </div>
            </div>
          </aside>
        )}
      </div>
    </div>
  );
}
