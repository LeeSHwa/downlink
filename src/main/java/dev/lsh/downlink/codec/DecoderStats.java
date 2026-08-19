package dev.lsh.downlink.codec;

public record DecoderStats (
        long errVersion,
        long errLength,
        long errCrc,
        long lostFrames
){
    public long resync() {
        return errVersion + errLength + errCrc;
    }
}
