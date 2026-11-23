#!/bin/sh
# Average days late per carrier: carrier,orders,average. Usage: delays.sh file
awk -F, 'NR > 1 { orders[$2]++; late[$2] += $5 }
END { for (c in orders)
        printf "%s,%d,%.2f\n", c, orders[c], late[c] / orders[c] }' "$1" |
  sort
