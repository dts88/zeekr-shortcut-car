/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.repair;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

public final class Mp4Repair {

    private static final long MAX_NAL_BYTES = 32L * 1024 * 1024;

    private static final int MAX_MOOV_BYTES = 64 * 1024 * 1024;

    private Mp4Repair() {
    }

    public enum Status {
        HEALTHY,
        REPAIRABLE,
        EMPTY,
        UNKNOWN
    }

    public static final class Scan {
        public final File file;
        public final Status status;
        public final long mdatBoxStart;
        public final long dataStart;
        public final long dataEnd;
        public final boolean largeHeader;

        Scan(File file, Status status, long mdatBoxStart, long dataStart, long dataEnd,
             boolean largeHeader) {
            this.file = file;
            this.status = status;
            this.mdatBoxStart = mdatBoxStart;
            this.dataStart = dataStart;
            this.dataEnd = dataEnd;
            this.largeHeader = largeHeader;
        }

        public long dataBytes() {
            return Math.max(0, dataEnd - dataStart);
        }
    }

    public static Scan scan(File file) {
        if (file == null || !file.isFile()) {
            return new Scan(file, Status.UNKNOWN, -1, -1, -1, false);
        }
        long length = file.length();
        if (length < 16) {
            return new Scan(file, Status.EMPTY, -1, -1, -1, false);
        }
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long pos = 0;
            long mdatBox = -1;
            long dataStart = -1;
            long dataEnd = -1;
            boolean large = false;
            byte[] head = new byte[16];
            while (pos + 8 <= length) {
                raf.seek(pos);
                raf.readFully(head, 0, 8);
                long size = readU32(head, 0);
                String type = readType(head, 4);
                int headerSize = 8;
                if (size == 1) {
                    if (pos + 16 > length) {
                        break;
                    }
                    raf.readFully(head, 8, 8);
                    size = readU64(head, 8);
                    headerSize = 16;
                }
                if ("moov".equals(type)) {
                    return new Scan(file, Status.HEALTHY, mdatBox, dataStart, dataEnd, large);
                }
                if ("mdat".equals(type)) {
                    mdatBox = pos;
                    dataStart = pos + headerSize;
                    large = headerSize == 16;
                    boolean bogus = size <= headerSize || pos + size > length;
                    dataEnd = bogus ? length : pos + size;
                    if (bogus) {
                        break;
                    }
                }
                if (size <= 0) {
                    break;
                }
                pos += size;
            }
            if (dataStart < 0) {
                return new Scan(file, Status.UNKNOWN, -1, -1, -1, false);
            }
            if (dataEnd - dataStart < 8) {
                return new Scan(file, Status.EMPTY, mdatBox, dataStart, dataEnd, large);
            }
            return new Scan(file, Status.REPAIRABLE, mdatBox, dataStart, dataEnd, large);
        } catch (IOException e) {
            return new Scan(file, Status.UNKNOWN, -1, -1, -1, false);
        }
    }

    public static final class Template {
        public final File source;
        final byte[] stsd;
        public final long timescale;
        public final long sampleTicks;
        public final int width;
        public final int height;
        public final boolean hevc;

        Template(File source, byte[] stsd, long timescale, long sampleTicks,
                 int width, int height, boolean hevc) {
            this.source = source;
            this.stsd = stsd;
            this.timescale = timescale;
            this.sampleTicks = sampleTicks;
            this.width = width;
            this.height = height;
            this.hevc = hevc;
        }

        public float fps() {
            return sampleTicks > 0 ? (float) timescale / sampleTicks : 0f;
        }
    }

    public static Template templateFrom(File healthy) throws IOException {
        byte[] moov = readMoov(healthy);
        int[] moovRange = {8, moov.length};
        int[] trak = null;
        int[] mdia = null;
        for (int[] candidate : findAll(moov, moovRange[0], moovRange[1], "trak")) {
            int[] m = find(moov, candidate[0], candidate[1], "mdia");
            if (m == null) {
                continue;
            }
            int[] hdlr = find(moov, m[0], m[1], "hdlr");
            if (hdlr != null && hdlr[1] - hdlr[0] >= 12
                    && "vide".equals(readType(moov, hdlr[0] + 8))) {
                trak = candidate;
                mdia = m;
                break;
            }
        }
        if (trak == null) {
            throw new IOException("参考文件里没有视频轨");
        }

        int[] mdhd = find(moov, mdia[0], mdia[1], "mdhd");
        if (mdhd == null) {
            throw new IOException("参考文件缺 mdhd");
        }
        int version = moov[mdhd[0]] & 0xFF;
        long timescale = version == 1
                ? readU32(moov, mdhd[0] + 20) : readU32(moov, mdhd[0] + 12);
        if (timescale <= 0) {
            throw new IOException("参考文件的时间刻度不合法");
        }

        int[] minf = find(moov, mdia[0], mdia[1], "minf");
        int[] stbl = minf == null ? null : find(moov, minf[0], minf[1], "stbl");
        int[] stsdRange = stbl == null ? null : find(moov, stbl[0], stbl[1], "stsd");
        if (stsdRange == null) {
            throw new IOException("参考文件缺 stsd（解码参数）");
        }
        byte[] stsd = new byte[(stsdRange[1] - stsdRange[0]) + 8];
        System.arraycopy(moov, stsdRange[0] - 8, stsd, 0, stsd.length);
        String codec = stsd.length >= 24 ? readType(stsd, 20) : "";
        boolean hevc = codec.startsWith("hvc") || codec.startsWith("hev");

        int[] stts = find(moov, stbl[0], stbl[1], "stts");
        long ticks = averageSampleTicks(moov, stts);
        if (ticks <= 0) {
            throw new IOException("参考文件算不出帧时长");
        }

        int[] tkhd = find(moov, trak[0], trak[1], "tkhd");
        int width = 0;
        int height = 0;
        if (tkhd != null) {
            int base = (moov[tkhd[0]] & 0xFF) == 1 ? tkhd[0] + 88 : tkhd[0] + 76;
            if (base + 8 <= tkhd[1]) {
                width = (int) (readU32(moov, base) >> 16);
                height = (int) (readU32(moov, base + 4) >> 16);
            }
        }
        return new Template(healthy, stsd, timescale, ticks, width, height, hevc);
    }

    private static long averageSampleTicks(byte[] moov, int[] stts) {
        if (stts == null || stts[1] - stts[0] < 8) {
            return 0;
        }
        long entries = readU32(moov, stts[0] + 4);
        long samples = 0;
        long total = 0;
        for (long i = 0; i < entries; i++) {
            int at = (int) (stts[0] + 8 + i * 8);
            if (at + 8 > stts[1]) {
                break;
            }
            long count = readU32(moov, at);
            long delta = readU32(moov, at + 4);
            samples += count;
            total += count * delta;
        }
        return samples > 0 ? Math.max(1, total / samples) : 0;
    }

    private static byte[] readMoov(File file) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long length = raf.length();
            long pos = 0;
            byte[] head = new byte[16];
            while (pos + 8 <= length) {
                raf.seek(pos);
                raf.readFully(head, 0, 8);
                long size = readU32(head, 0);
                String type = readType(head, 4);
                if (size == 1) {
                    if (pos + 16 > length) {
                        break;
                    }
                    raf.readFully(head, 8, 8);
                    size = readU64(head, 8);
                }
                if ("moov".equals(type)) {
                    if (size < 8 || size > MAX_MOOV_BYTES || pos + size > length) {
                        throw new IOException("参考文件的索引不完整");
                    }
                    byte[] moov = new byte[(int) size];
                    raf.seek(pos);
                    raf.readFully(moov);
                    return moov;
                }
                if (size <= 0 || pos + size > length) {
                    break;
                }
                pos += size;
            }
        }
        throw new IOException("参考文件里没有索引（它自己也没封口）");
    }

    public interface Progress {
        void onProgress(long done, long total);
    }

    public static final class Repaired {
        public final File file;
        public final int samples;
        public final int syncSamples;
        public final long durationMs;
        public final long tailIgnored;
        public final long otherBytes;
        private final long originalLength;
        private final long headerPos;
        private final byte[] headerBytes;

        Repaired(File file, int samples, int syncSamples, long durationMs, long tailIgnored, long otherBytes,
                 long originalLength, long headerPos, byte[] headerBytes) {
            this.file = file;
            this.samples = samples;
            this.syncSamples = syncSamples;
            this.durationMs = durationMs;
            this.tailIgnored = tailIgnored;
            this.otherBytes = otherBytes;
            this.originalLength = originalLength;
            this.headerPos = headerPos;
            this.headerBytes = headerBytes;
        }

        public void rollback() throws IOException {
            try (RandomAccessFile raf = new RandomAccessFile(file, "rw")) {
                raf.setLength(originalLength);
                raf.seek(headerPos);
                raf.write(headerBytes);
            }
        }
    }

    public static Repaired repair(File broken, Template template, Progress progress)
            throws IOException {
        Scan scan = scan(broken);
        if (scan.status != Status.REPAIRABLE) {
            throw new IOException("这个文件不需要修，或者修不了：" + scan.status);
        }
        Samples samples = walk(broken, scan, template.hevc, progress);
        if (samples.count == 0) {
            throw new IOException("一帧都没认出来，可能不是本应用录的");
        }

        long originalLength = broken.length();
        byte[] header = new byte[scan.largeHeader ? 16 : 8];
        try (RandomAccessFile raf = new RandomAccessFile(broken, "r")) {
            raf.seek(scan.mdatBoxStart);
            raf.readFully(header);
        }

        long mdatBytes = originalLength - scan.mdatBoxStart;
        if (!scan.largeHeader && mdatBytes > 0xFFFFFFFFL) {
            throw new IOException("文件超过 4GB，但盒子头是 32 位的，改不了");
        }

        byte[] moov = buildMoov(template, samples);
        try (RandomAccessFile raf = new RandomAccessFile(broken, "rw")) {
            raf.seek(originalLength);
            raf.write(moov);
            raf.seek(scan.mdatBoxStart);
            if (scan.largeHeader) {
                byte[] patch = new byte[8];
                writeU64(patch, 0, mdatBytes);
                raf.seek(scan.mdatBoxStart + 8);
                raf.write(patch);
            } else {
                byte[] patch = new byte[4];
                writeU32(patch, 0, mdatBytes);
                raf.write(patch);
            }
            raf.getFD().sync();
        }

        long durationMs = samples.count * template.sampleTicks * 1000L / template.timescale;
        return new Repaired(broken, samples.count, samples.syncCount, durationMs,
                scan.dataEnd - samples.consumedTo, samples.otherBytes, originalLength, scan.mdatBoxStart, header);
    }

    static final class Samples {
        long[] offsets = new long[1024];
        int[] sizes = new int[1024];
        int count;
        int[] syncs = new int[256];
        int syncCount;
        long consumedTo;
        long otherBytes;

        void add(long offset, long size, boolean sync) {
            if (count == offsets.length) {
                long[] o = new long[count * 2];
                int[] s = new int[count * 2];
                System.arraycopy(offsets, 0, o, 0, count);
                System.arraycopy(sizes, 0, s, 0, count);
                offsets = o;
                sizes = s;
            }
            offsets[count] = offset;
            sizes[count] = (int) size;
            count++;
            if (sync) {
                if (syncCount == syncs.length) {
                    int[] t = new int[syncCount * 2];
                    System.arraycopy(syncs, 0, t, 0, syncCount);
                    syncs = t;
                }
                syncs[syncCount++] = count;
            }
        }
    }

    private static Samples walk(File file, Scan scan, boolean hevc, Progress progress)
            throws IOException {
        Samples out = new Samples();
        long total = scan.dataBytes();
        long end = scan.dataEnd;
        long pos = scan.dataStart;
        long sampleStart = -1;
        long sampleSize = 0;
        boolean sampleSync = false;
        boolean haveSlice = false;
        long lastReport = 0;

        try (Reader in = new Reader(file)) {
            while (pos + 4 <= end) {
                Nal nal = readNal(in, pos, end, hevc);
                long next = -1;
                if (nal != null) {
                    long after = pos + 4 + nal.length;
                    if (after < end && readNal(in, after, end, hevc) == null) {
                        long inner = resync(in, pos + 1, after, end, hevc);
                        if (inner >= 0) {
                            nal = null;
                            next = inner;
                        }
                    }
                } else {
                    next = resync(in, pos + 1, end, end, hevc);
                }
                if (nal == null) {
                    if (next < 0) {
                        break;
                    }
                    if (sampleStart >= 0) {
                        out.add(sampleStart, sampleSize, sampleSync);
                        sampleStart = -1;
                    }
                    out.otherBytes += next - pos;
                    pos = next;
                    continue;
                }

                boolean starts = sampleStart < 0 || (haveSlice && (!nal.slice || nal.newPicture));
                if (starts) {
                    if (sampleStart >= 0) {
                        out.add(sampleStart, sampleSize, sampleSync);
                    }
                    sampleStart = pos;
                    sampleSize = 0;
                    sampleSync = false;
                    haveSlice = false;
                }
                sampleSize += 4 + nal.length;
                if (nal.slice) {
                    haveSlice = true;
                    if (nal.key) {
                        sampleSync = true;
                    }
                }

                pos += 4 + nal.length;
                if (progress != null && pos - lastReport > (4 << 20)) {
                    lastReport = pos;
                    progress.onProgress(pos - scan.dataStart, total);
                }
            }
        }
        if (sampleStart >= 0) {
            out.add(sampleStart, sampleSize, sampleSync);
        }
        out.consumedTo = pos;
        if (progress != null) {
            progress.onProgress(total, total);
        }
        return out;
    }

    static final class Nal {
        final long length;
        final boolean slice;
        final boolean key;
        final boolean newPicture;
        final boolean opensPicture;

        Nal(long length, boolean slice, boolean key, boolean newPicture, boolean opensPicture) {
            this.length = length;
            this.slice = slice;
            this.key = key;
            this.newPicture = newPicture;
            this.opensPicture = opensPicture;
        }
    }

    private static final int RUN_NALS = 3;

    static Nal readNal(Reader in, long pos, long end, boolean hevc) throws IOException {
        if (pos + 4 > end) {
            return null;
        }
        byte[] head = in.head;
        if (!in.read(pos, head, 0, 4)) {
            return null;
        }
        long length = readU32(head, 0);
        int headerBytes = hevc ? 2 : 1;
        if (length < headerBytes || length > MAX_NAL_BYTES || pos + 4 + length > end) {
            return null;
        }
        int peek = (int) Math.min(3, length);
        if (!in.read(pos + 4, head, 4, peek)) {
            return null;
        }
        int b0 = head[4] & 0xFF;
        if ((b0 & 0x80) != 0) {
            return null;
        }
        int type;
        boolean slice;
        boolean key;
        boolean opener;
        if (hevc) {
            int b1 = head[5] & 0xFF;
            type = (b0 >> 1) & 0x3F;
            int layer = ((b0 & 1) << 5) | (b1 >> 3);
            if (layer != 0 || (b1 & 0x07) == 0) {
                return null;
            }
            boolean vcl = type <= 9 || (type >= 16 && type <= 21);
            if (!vcl && (type < 32 || type > 40)) {
                return null;
            }
            slice = vcl;
            key = type >= 16 && type <= 21;
            opener = (type >= 32 && type <= 35) || type == 39;
        } else {
            type = b0 & 0x1F;
            int ref = (b0 >> 5) & 0x03;
            if (type < 1 || type > 12) {
                return null;
            }
            if ((type == 5 || type == 7 || type == 8) && ref == 0) {
                return null;
            }
            if ((type == 6 || type >= 9) && ref != 0) {
                return null;
            }
            slice = type <= 5;
            key = type == 5;
            opener = type >= 6 && type <= 9;
        }
        boolean newPicture = slice && peek >= headerBytes + 1 && (head[4 + headerBytes] & 0x80) != 0;
        return new Nal(length, slice, key, newPicture, slice ? newPicture : opener);
    }

    static long resync(Reader in, long from, long to, long end, boolean hevc) throws IOException {
        for (long p = from; p < to && p + 4 <= end; p++) {
            if (opensRun(in, p, end, hevc)) {
                return p;
            }
        }
        return -1;
    }

    private static boolean opensRun(Reader in, long p, long end, boolean hevc) throws IOException {
        Nal first = readNal(in, p, end, hevc);
        if (first == null || !first.opensPicture) {
            return false;
        }
        long q = p + 4 + first.length;
        for (int i = 1; i < RUN_NALS; i++) {
            if (q == end) {
                return true;
            }
            Nal next = readNal(in, q, end, hevc);
            if (next == null) {
                return false;
            }
            q += 4 + next.length;
        }
        return true;
    }

    static final class Reader implements Closeable {
        private final RandomAccessFile raf;
        private final byte[] block = new byte[1 << 20];
        private long blockStart = -1;
        private int blockLength;
        final byte[] head = new byte[8];

        Reader(File file) throws IOException {
            raf = new RandomAccessFile(file, "r");
        }

        boolean read(long pos, byte[] out, int at, int length) throws IOException {
            if (blockStart < 0 || pos < blockStart || pos + length > blockStart + blockLength) {
                raf.seek(pos);
                blockStart = pos;
                blockLength = 0;
                int n;
                while (blockLength < block.length
                        && (n = raf.read(block, blockLength, block.length - blockLength)) > 0) {
                    blockLength += n;
                }
                if (length > blockLength) {
                    return false;
                }
            }
            System.arraycopy(block, (int) (pos - blockStart), out, at, length);
            return true;
        }

        @Override
        public void close() throws IOException {
            raf.close();
        }
    }

    private static byte[] buildMoov(Template t, Samples s) {
        long mediaDuration = (long) s.count * t.sampleTicks;
        long movieDuration = mediaDuration * 1000L / t.timescale;

        byte[] mvhd = fullBox("mvhd", 0, 0, cat(
                u32(0), u32(0), u32(1000), u32(movieDuration),
                u32(0x00010000L), u16(0x0100), u16(0), u32(0), u32(0),
                matrix(), new byte[24], u32(2)));

        byte[] tkhd = fullBox("tkhd", 0, 0x7, cat(
                u32(0), u32(0), u32(1), u32(0), u32(movieDuration),
                new byte[8], u16(0), u16(0), u16(0), u16(0),
                matrix(), u32((long) t.width << 16), u32((long) t.height << 16)));

        byte[] mdhd = fullBox("mdhd", 0, 0, cat(
                u32(0), u32(0), u32(t.timescale), u32(mediaDuration),
                u16(0x55C4), u16(0)));

        byte[] hdlr = fullBox("hdlr", 0, 0, cat(
                u32(0), type("vide"), new byte[12], new byte[]{'v', 'i', 'd', 'e', 0}));

        byte[] vmhd = fullBox("vmhd", 0, 1, new byte[8]);
        byte[] dref = fullBox("dref", 0, 0, cat(u32(1), fullBox("url ", 0, 1, new byte[0])));
        byte[] dinf = box("dinf", dref);

        byte[] stts = fullBox("stts", 0, 0, cat(u32(1), u32(s.count), u32(t.sampleTicks)));

        byte[] syncList = new byte[4 * s.syncCount];
        for (int i = 0; i < s.syncCount; i++) {
            writeU32(syncList, i * 4, s.syncs[i]);
        }
        byte[] stss = fullBox("stss", 0, 0, cat(u32(s.syncCount), syncList));

        byte[] stsc = fullBox("stsc", 0, 0, cat(u32(1), u32(1), u32(1), u32(1)));

        byte[] sizeList = new byte[4 * s.count];
        for (int i = 0; i < s.count; i++) {
            writeU32(sizeList, i * 4, s.sizes[i]);
        }
        byte[] stsz = fullBox("stsz", 0, 0, cat(u32(0), u32(s.count), sizeList));

        byte[] offsetList = new byte[8 * s.count];
        for (int i = 0; i < s.count; i++) {
            writeU64(offsetList, i * 8, s.offsets[i]);
        }
        byte[] co64 = fullBox("co64", 0, 0, cat(u32(s.count), offsetList));

        byte[] stbl = box("stbl", t.stsd, stts, stss, stsc, stsz, co64);
        byte[] minf = box("minf", vmhd, dinf, stbl);
        byte[] mdia = box("mdia", mdhd, hdlr, minf);
        byte[] trak = box("trak", tkhd, mdia);
        return box("moov", mvhd, trak);
    }

    static byte[] box(String type, byte[]... parts) {
        int length = 8;
        for (byte[] part : parts) {
            length += part.length;
        }
        byte[] out = new byte[length];
        writeU32(out, 0, length);
        System.arraycopy(type(type), 0, out, 4, 4);
        int at = 8;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, out, at, part.length);
            at += part.length;
        }
        return out;
    }

    static byte[] fullBox(String type, int version, int flags, byte[]... parts) {
        byte[] head = new byte[4];
        head[0] = (byte) version;
        head[1] = (byte) (flags >> 16);
        head[2] = (byte) (flags >> 8);
        head[3] = (byte) flags;
        byte[][] all = new byte[parts.length + 1][];
        all[0] = head;
        System.arraycopy(parts, 0, all, 1, parts.length);
        return box(type, all);
    }

    private static byte[] matrix() {
        return cat(u32(0x00010000L), u32(0), u32(0),
                u32(0), u32(0x00010000L), u32(0),
                u32(0), u32(0), u32(0x40000000L));
    }

    static byte[] cat(byte[]... parts) {
        int length = 0;
        for (byte[] part : parts) {
            length += part.length;
        }
        byte[] out = new byte[length];
        int at = 0;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, out, at, part.length);
            at += part.length;
        }
        return out;
    }

    static byte[] u16(int value) {
        return new byte[]{(byte) (value >> 8), (byte) value};
    }

    static byte[] u32(long value) {
        byte[] out = new byte[4];
        writeU32(out, 0, value);
        return out;
    }

    static byte[] type(String fourcc) {
        byte[] out = new byte[4];
        for (int i = 0; i < 4; i++) {
            out[i] = (byte) fourcc.charAt(i);
        }
        return out;
    }

    static void writeU32(byte[] out, int at, long value) {
        out[at] = (byte) (value >> 24);
        out[at + 1] = (byte) (value >> 16);
        out[at + 2] = (byte) (value >> 8);
        out[at + 3] = (byte) value;
    }

    static void writeU64(byte[] out, int at, long value) {
        for (int i = 0; i < 8; i++) {
            out[at + i] = (byte) (value >> (56 - 8 * i));
        }
    }

    static long readU32(byte[] in, int at) {
        return ((long) (in[at] & 0xFF) << 24) | ((in[at + 1] & 0xFF) << 16)
                | ((in[at + 2] & 0xFF) << 8) | (in[at + 3] & 0xFF);
    }

    static long readU64(byte[] in, int at) {
        long value = 0;
        for (int i = 0; i < 8; i++) {
            value = (value << 8) | (in[at + i] & 0xFF);
        }
        return value;
    }

    static String readType(byte[] in, int at) {
        return new String(new char[]{
                (char) (in[at] & 0xFF), (char) (in[at + 1] & 0xFF),
                (char) (in[at + 2] & 0xFF), (char) (in[at + 3] & 0xFF)});
    }

    private static int[] find(byte[] data, int start, int end, String type) {
        List<int[]> all = findAll(data, start, end, type);
        return all.isEmpty() ? null : all.get(0);
    }

    private static List<int[]> findAll(byte[] data, int start, int end, String type) {
        List<int[]> found = new ArrayList<>();
        int at = start;
        while (at + 8 <= end) {
            long size = readU32(data, at);
            String kind = readType(data, at + 4);
            int headerSize = 8;
            if (size == 1) {
                if (at + 16 > end) {
                    break;
                }
                size = readU64(data, at + 8);
                headerSize = 16;
            }
            if (size < headerSize || at + size > end) {
                break;
            }
            if (type.equals(kind)) {
                found.add(new int[]{at + headerSize, (int) (at + size)});
            }
            at += (int) size;
        }
        return found;
    }
}
