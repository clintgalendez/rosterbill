package io.rosterbill.timesheet.shift;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param nextCursor pass this back to get the next page; null on the last page
 */
record ShiftPage(List<ShiftResponse> items, @Nullable String nextCursor) {}
