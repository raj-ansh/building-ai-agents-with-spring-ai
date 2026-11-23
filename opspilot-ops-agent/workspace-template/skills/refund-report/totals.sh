#!/bin/sh
# Refunds per reason: reason,count,total. Usage: totals.sh refunds.csv
awk -F, 'NR > 1 { count[$4]++; sum[$4] += $3 }
END { for (r in count) printf "%s,%d,%.2f\n", r, count[r], sum[r] }' "$1" |
  sort
