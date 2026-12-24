import { useEffect, useState } from 'react';
import { Check, Copy, Download, FileCode2 } from 'lucide-react';
import type { ModFileEntry, ModTreeResponse } from '../types/bazaar.ts';
import { formatBytes } from '../lib/format.ts';

interface ModExplorerViewProps {
  onDownloadMod: () => void;
  downloading: boolean;
}

export function ModExplorerView({ onDownloadMod, downloading }: ModExplorerViewProps) {
  const [files, setFiles] = useState<ModFileEntry[]>([]);
  const [selectedPath, setSelectedPath] = useState<string>('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    let active = true;
    async function loadTree() {
      setLoading(true);
      setError(null);
      try {
        const res = await fetch('/api/mod/tree');
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
        const data = (await res.json()) as ModTreeResponse;
        if (!active) return;
        setFiles(data.files);
        const preferred =
          data.files.find((f) => f.path.endsWith('FlipScoringEngine.java')) ?? data.files[0];
        if (preferred) {
          setSelectedPath(preferred.path);
        }
      } catch (err) {
        if (!active) return;
        setError(err instanceof Error ? err.message : 'Unable to load mod project source');
      } finally {
        if (active) setLoading(false);
      }
    }
    loadTree();
    return () => {
      active = false;
    };
  }, []);

  const activeFile = files.find((f) => f.path === selectedPath) ?? null;

  async function handleCopyFile() {
    if (!activeFile) return;
    try {
      await navigator.clipboard.writeText(activeFile.content);
      setCopied(true);
      setTimeout(() => setCopied(false), 1600);
    } catch {
      setCopied(false);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl font-semibold tracking-tight text-[#E6EDF3]">
            Fabric 26.2+ Mod Source
          </h1>
          <p className="mt-1 text-sm text-[#8B949E]">
            Complete modular Java 25 unobfuscated project served directly from{' '}
            <span className="font-mono text-xs text-[#CBD5E1]">minecraft-mod/bazaarflipper/</span>.{' '}
            {files.length > 0 && `${files.length} files included in download.`}
          </p>
        </div>
        <button
          type="button"
          onClick={onDownloadMod}
          disabled={downloading}
          className="inline-flex items-center gap-2 rounded-md bg-[#E0A639] px-4 py-2 text-xs font-semibold text-[#0C1016] hover:bg-[#F0B84B] disabled:opacity-60 transition-colors cursor-pointer whitespace-nowrap"
        >
          <Download className="h-3.5 w-3.5" aria-hidden="true" />
          {downloading ? 'Preparing ZIP' : 'Download Full Project (.zip)'}
        </button>
      </div>

      {error ? (
        <div className="rounded-lg border border-[#3B2326] bg-[#161215] px-6 py-8 text-center text-sm text-[#FCA5A5]">
          {error}
        </div>
      ) : (
        <div className="grid grid-cols-1 overflow-hidden rounded-lg border border-[#232C3B] bg-[#131922] lg:grid-cols-[310px_1fr]">
          {/* File tree sidebar */}
          <aside className="max-h-[640px] overflow-y-auto border-b border-[#232C3B] bg-[#0F141C] lg:border-b-0 lg:border-r">
            <div className="border-b border-[#232C3B] px-4 py-2.5 text-xs font-medium text-[#8B949E]">
              bazaarflipper/
            </div>
            {loading ? (
              <div className="space-y-2 p-4">
                {Array.from({ length: 10 }).map((_, i) => (
                  <div key={i} className="h-5 animate-pulse rounded bg-[#1B2330]" />
                ))}
              </div>
            ) : (
              <ul className="py-1.5">
                {files.map((file) => {
                  const selected = file.path === selectedPath;
                  const shortName = file.path.split('/').pop() ?? file.path;
                  const folderPath = file.path.includes('/')
                    ? file.path.slice(0, file.path.lastIndexOf('/'))
                    : 'root';
                  return (
                    <li key={file.path}>
                      <button
                        type="button"
                        onClick={() => setSelectedPath(file.path)}
                        className={`flex w-full items-start gap-2.5 px-3.5 py-2 text-left transition-colors cursor-pointer ${
                          selected
                            ? 'bg-[#1D2736] text-[#E6EDF3]'
                            : 'text-[#94A3B8] hover:bg-[#161D28] hover:text-[#E6EDF3]'
                        }`}
                      >
                        <FileCode2
                          className={`mt-0.5 h-3.5 w-3.5 shrink-0 ${
                            selected ? 'text-[#E0A639]' : 'text-[#64748B]'
                          }`}
                          aria-hidden="true"
                        />
                        <div className="min-w-0 flex-1">
                          <div className="truncate font-mono text-[12px] font-medium">
                            {shortName}
                          </div>
                          <div className="truncate text-[10px] text-[#64748B]">
                            {folderPath} · {formatBytes(file.size)}
                          </div>
                        </div>
                      </button>
                    </li>
                  );
                })}
              </ul>
            )}
          </aside>

          {/* Code viewer */}
          <div className="flex min-w-0 flex-col bg-[#0C1016]">
            <div className="flex items-center justify-between gap-4 border-b border-[#232C3B] bg-[#131922] px-4 py-2.5">
              <span className="truncate font-mono text-xs text-[#CBD5E1]">
                {activeFile ? activeFile.path : 'Select a file'}
              </span>
              {activeFile && (
                <button
                  type="button"
                  onClick={handleCopyFile}
                  className="inline-flex items-center gap-1.5 rounded border border-[#303B4E] bg-[#1B2330] px-2.5 py-1 text-[11px] font-medium text-[#E6EDF3] hover:bg-[#242F40] transition-colors cursor-pointer whitespace-nowrap shrink-0"
                >
                  {copied ? (
                    <>
                      <Check className="h-3 w-3 text-[#4ADE80]" aria-hidden="true" />
                      Copied
                    </>
                  ) : (
                    <>
                      <Copy className="h-3 w-3 text-[#94A3B8]" aria-hidden="true" />
                      Copy File
                    </>
                  )}
                </button>
              )}
            </div>
            <div className="max-h-[594px] overflow-auto p-4 font-mono text-[12px] leading-[1.6] text-[#CBD5E1]">
              {activeFile ? (
                <table className="w-full border-collapse">
                  <tbody>
                    {activeFile.content.split('\n').map((line, i) => (
                      <tr key={i} className="hover:bg-[#131922]">
                        <td className="w-10 select-none pr-4 text-right align-top text-[#475569] tabular-nums">
                          {i + 1}
                        </td>
                        <td className="whitespace-pre text-[#E6EDF3]">{line || ' '}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              ) : (
                <p className="text-xs text-[#64748B]">Loading file contents...</p>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
