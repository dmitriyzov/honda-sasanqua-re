/* Types for the V850 sub-CPU image (SYS_INF_subcpu.bin, Ghidra project crv-bcan).
 * Parsed into the program by ApplyTypes.java. Layouts are MEASURED from the firmware;
 * generic field names (fNN) mean the role is not known yet.
 * See docs/notes/SubCPU-RTOS-Dispatch-Map.txt and CLOCK-to-iMID-path.txt. */

/* 16-byte RTOS message, posted with rtos_post(&msg) (entry 0xcced4). */
typedef struct RtosMsg {
    unsigned char  dest;      /* destination task id (index into rtos_task_handlers) */
    unsigned char  src;       /* source task id */
    unsigned char  code;      /* message code (task-specific; 3 = "send frame" for GA-Net) */
    unsigned char  sub;       /* sub-code */
    void          *ptr;       /* data buffer OR a callback code address */
    unsigned short len;
    unsigned short f0a;
    void          *extra;     /* often a GanetDesc* */
} RtosMsg;

/* 0x18-byte GA-Net transmit descriptor (task 0x40 -> 0x1a/0x35, task 0x3f/0x1b -> 0x35). */
typedef struct GanetDesc {
    unsigned char  type;      /* 1/2/4/5 seen; 5 is special-cased by the GA-Net TX task */
    unsigned char  f01;
    unsigned char  tag;       /* 0x2e/0x2f (0x3f,0x1b) 0x38/0xc8 (0x40) */
    unsigned char  f03;       /* 0xc8 seen */
    void          *p0;        /* header (dest 0x1a route) or data (dest 0x35 route) */
    void          *p1;        /* data (dest 0x1a route) */
    unsigned int   f0c;
    unsigned short len0;      /* header len (3) / data len */
    unsigned short len1;      /* data len (dest 0x1a route) */
    unsigned short f14;
    unsigned char  f16;
    unsigned char  f17;
} GanetDesc;

/* MiconMsg routing table entry @0x18880 (HU -> sub-CPU). */
typedef struct MiconRoute {
    unsigned char group;
    unsigned char subid;      /* Request* = 0x80|n, *Info = n, Result = 0x40|n */
    unsigned char code;       /* code posted to the task */
    unsigned char task;       /* destination task id */
} MiconRoute;

/* Clock slot (task 0x04), 2 of them @0x03FF7EAC; boot default 2013-01-01 01:00. */
typedef struct ClockSlot {
    unsigned short year;
    unsigned char  month;
    unsigned char  day;
    unsigned char  hour;
    unsigned char  minute;
    unsigned char  f6;
    unsigned char  f7;
} ClockSlot;

/* Broken-down time returned by clock_get(slot, &out). */
typedef struct ClockTime {
    unsigned short year;
    unsigned char  month;
    unsigned char  day;
    unsigned char  hour;
    unsigned char  minute;
    unsigned char  second;
    unsigned char  dow;       /* 0 = Sunday */
} ClockTime;
