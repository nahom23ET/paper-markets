# 4. How paper trades are filled

**Decision.** A trade fills at the best real bid or ask and never for more than the size shown there. The user
confirms a price, and the trade is refused if it got worse or the quote is too old. For ten minutes the app remembers how much of
a price level a user already took.

**Why.** Filling at the middle price, or without a size limit, would give profits nobody could make in reality.

**Price.** Large orders have to be split, and unlike in reality other traders do not react. After ten minutes the same
shown size can be taken again.
