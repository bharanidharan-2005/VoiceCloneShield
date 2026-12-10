import React from 'react';

export function DataTable({ columns, rows, rowKey, emptyState }) {
  if (!rows || rows.length === 0) {
    return emptyState || null;
  }

  return (
    <div className="w-full overflow-x-auto rounded-xl border border-[#1E2D45] bg-[#0D1424]">
      <table className="w-full min-w-[680px] text-left text-xs">
        <thead className="border-b border-[#1E2D45] bg-[#111C30] text-[11px] font-semibold uppercase tracking-wider text-slate-400">
          <tr>
            {columns.map((col) => (
              <th
                key={col.key}
                className={`px-4 py-3 ${col.align === 'right' ? 'text-right' : 'text-left'}`}
              >
                {col.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-[#1E2D45]/70">
          {rows.map((row, idx) => (
            <tr
              key={rowKey ? rowKey(row, idx) : idx}
              className="transition-colors duration-100 hover:bg-[#17243A]/65"
            >
              {columns.map((col) => (
                <td
                  key={col.key}
                  className={`px-4 py-3 align-middle ${col.align === 'right' ? 'text-right' : 'text-left'}`}
                >
                  {col.render(row)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
