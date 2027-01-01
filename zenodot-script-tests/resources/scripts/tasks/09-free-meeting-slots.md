# Free slots in several calendars

busy lists the appointments of several people on one day as name, start and end. Find all the times between dayStart and dayEnd when nobody has an appointment and that are at least minMinutes long. Appointments can overlap each other and can reach beyond the working day. An appointment that ends at 11:00 leaves the time from 11:00 on free. Return each longest possible free period once, in time order, as HH:mm-HH:mm.

**Result:** List<String>: free periods, e.g. "12:00-13:00"
