import React from 'react';
import { scoreColor } from './StatusBadge';

interface HealthGaugeProps {
  score: number | null;
  grade?: string;
  label?: string;
  size?: number;
}

export function HealthGauge({ score, grade, label, size = 148 }: HealthGaugeProps) {
  const normalized = score != null ? Math.max(0, Math.min(100, score)) : 0;
  const strokeWidth = size >= 120 ? 12 : 8;
  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;
  const dashOffset = circumference * (1 - normalized / 100);
  const color = scoreColor(score);

  return (
    <div className="relative flex items-center justify-center" style={{ width: size, height: size }}>
      <svg width={size} height={size} className="-rotate-90">
        <circle cx={size / 2} cy={size / 2} r={radius} fill="none" stroke="#E8DFD5" strokeWidth={strokeWidth} />
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke={color}
          strokeWidth={strokeWidth}
          strokeDasharray={circumference}
          strokeDashoffset={score != null ? dashOffset : circumference}
          strokeLinecap="round"
          className="transition-all duration-700 ease-out"
        />
      </svg>
      <div className="absolute inset-0 flex flex-col items-center justify-center">
        <span className={`font-mono font-bold tracking-tight text-ink ${size >= 120 ? 'text-4xl' : 'text-xl'}`}>
          {score != null ? score : '--'}
        </span>
        <span className="text-[10px] font-semibold uppercase tracking-wider text-ink-subtle">
          {grade ? `Grade ${grade}` : label || 'Score'}
        </span>
      </div>
    </div>
  );
}
