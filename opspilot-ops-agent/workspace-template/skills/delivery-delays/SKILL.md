---
name: delivery-delays
description: Report the average delivery delay per carrier.
---

# Delivery delays

Follow these steps exactly.

1. Run this command with the Bash tool:
   `sh skills/delivery-delays/delays.sh exports/deliveries.csv`
   It prints one line per carrier: carrier, orders, average days late.
2. Write the report with the Write tool to
   `/workspace/reports/delivery-delays.md`:
   - the title `# Delivery delays`
   - a Markdown table with the columns Carrier, Orders and Average
     days late
   - one sentence naming the carrier with the longest average delay.

Never change the export files.
