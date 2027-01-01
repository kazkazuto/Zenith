package dev.zenith.feature.emote;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javax.sound.sampled.AudioFormat;
import net.fabricmc.fabric.api.client.sound.v1.FabricSoundInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.FiniteAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;

/** One continuous channel per audible dance. The animation and the decoder share a clock. */
final class EmoteSound extends AbstractTickableSoundInstance implements FabricSoundInstance {
    private final Player dancer;
    private final Move move;
    private final long start;
    private final int range;
    private int gain;

    EmoteSound(Player dancer, Move move, long start, int gain, int range) {
        super(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("zenith","emote_"+move.id())),
            SoundSource.PLAYERS, RandomSource.create());
        this.dancer=dancer;
        this.move=move;
        this.start=start;
        this.range=range;
        this.gain=gain;
        relative=dancer==Minecraft.getInstance().player;
        // Minecraft's default falloff ends at 16 blocks. Use Zenith's viewing distance instead.
        attenuation=Attenuation.NONE;
        tick();
    }

    void gain(int value) { gain=value; }

    @Override public void tick() {
        Player listener=Minecraft.getInstance().player;
        if(listener==null || dancer.isRemoved() || !dancer.isAlive()) { stop(); return; }
        volume=gain*.01f;
        if(!relative) {
            x=dancer.getX(); y=dancer.getEyeY(); z=dancer.getZ();
            volume*=1-.8f*Math.clamp(listener.distanceTo(dancer)/range,0f,1f);
        }
    }

    void silence() {
        stop();
        Minecraft.getInstance().getSoundManager().stop(this);
    }

    @Override public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary library,Identifier path,boolean loop) {
        return library.getStream(path,false).thenApplyAsync(stream->{
            try(stream) {
                var data=((FiniteAudioStream)stream).readAll();
                return new Loop(stream.getFormat(),data,move,start);
            } catch(IOException e) { throw new CompletionException(e); }
        });
    }

    /** Decode once off-thread. OpenAL can queue across the seam without reopening the Ogg. */
    static final class Loop implements AudioStream {
        private final AudioFormat format;
        private final ByteBuffer pcm;
        private int cursor;

        Loop(AudioFormat input,ByteBuffer data,Move move,long start) throws IOException {
            this(input,phrase(input,data,move),move.soundPeriod(),start);
        }

        private static ByteBuffer phrase(AudioFormat format,ByteBuffer data,Move move) throws IOException {
            if(move.repeats()==1) return data;
            // Six Seven ends on "highway". Mystery plays its whole song and joins on the
            // beat, from the first note to the same note four phrases later. Include the seam crossfade.
            boolean six=move.id().equals("sixseven");
            int first=Math.round(format.getSampleRate()*(six?.32f:.0326f));
            int count=(int)Math.round(format.getSampleRate()*(six?2.501333:move.duration()/1000.));
            int bytes=format.getFrameSize();
            count+=Math.round(format.getSampleRate()*.008f);
            if((first+count)*bytes>data.remaining()) throw new IOException("Incomplete emote phrase");
            return data.slice(data.position()+first*bytes,count*bytes);
        }

        Loop(AudioFormat input,ByteBuffer data,double period,long start) throws IOException {
            int frame=input.getFrameSize();
            if(input.getSampleSizeInBits()!=16 || frame<2 || data.remaining()<frame*100)
                throw new IOException("Invalid emote audio");
            var samples=data.slice().order(input.isBigEndian()?ByteOrder.BIG_ENDIAN:ByteOrder.LITTLE_ENDIAN);
            int end=samples.remaining()/frame, first=0;
            // Remove capture padding (Scenario has over 600 ms at the end).
            while(first<end && quiet(samples,first,frame)) first++;
            while(end>first && quiet(samples,end-1,frame)) end--;
            int blend=Math.min((int)(input.getSampleRate()*.008),(end-first)/4);
            if(blend<1) throw new IOException("Empty emote audio");
            // Match the loop to the motion in PCM frames. Changing the sample rate
            // here would detune every note, especially on clips with a silent tail.
            format=input;
            int length=(int)Math.round(input.getSampleRate()*(double)period/1000);
            for(int i=0;i<blend;i++) {
                float t=(float)i/blend;
                for(int c=0;c<frame;c+=2) {
                    int tail=(end-blend+i)*frame+c, head=(first+i)*frame+c;
                    samples.putShort(tail,(short)Math.round(samples.getShort(tail)*(1-t)+samples.getShort(head)*t));
                }
            }
            var clean=samples.slice((first+blend)*frame,(end-first-blend)*frame).order(samples.order());
            pcm=fit(clean,frame,length,Math.round(input.getSampleRate()));
            cursor=(int)Math.floorMod(Math.round((Util.getMillis()-start)*length/period),length)*frame;
        }

        // Sparse waveform-similarity overlap-add. Most of the recording is copied
        // verbatim. Space the small edits across the track to keep gestures in sync.
        private static ByteBuffer fit(ByteBuffer source,int frame,int target,int rate) throws IOException {
            int frames=source.remaining()/frame;
            int difference=target-frames;
            if(difference==0) return source;
            int overlap=rate/80; // 12.5 ms
            if(rate<8000 || frames<rate/2 || Math.abs(difference)>frames/10)
                throw new IOException("Emote audio does not match the animation");
            int edits=Math.max(1,(int)Math.round(Math.abs(difference)/(rate*.014)));
            var out=ByteBuffer.allocateDirect(target*frame).order(source.order());
            int read=0,adjusted=0;
            for(int i=1;i<=edits;i++) {
                int center=(int)((i-.5)*frames/edits);
                int shift=(int)Math.round(difference*(double)i/edits)-adjusted;
                // Prefer a low-energy join and align the waveforms around it.
                int radius=Math.min(rate/10,frames/edits/5);
                int search=i==edits?0:Math.min(rate/180,Math.abs(shift)/2);
                double best=Double.POSITIVE_INFINITY;
                int cut=center,step=shift;
                for(int pos=center-radius;pos<=center+radius;pos+=rate/250) {
                    if(pos<read || pos-shift-search<0 || pos+overlap>frames || pos-shift+search+overlap>frames) continue;
                    for(int delta=shift-search;delta<=shift+search;delta+=4) {
                        double error=0;
                        for(int j=0;j<overlap && error<best;j+=8) {
                            int a=source.getShort((pos+j)*frame);
                            int b=source.getShort((pos+j-delta)*frame);
                            error+=((double)a-b)*(a-b);
                        }
                        if(error<best) { best=error; cut=pos; step=delta; }
                    }
                }
                if(cut<read || cut-step<0 || cut+overlap>frames || cut-step+overlap>frames)
                    throw new IOException("Invalid emote splice");
                out.put(source.slice(read*frame,(cut-read)*frame));
                for(int j=0;j<overlap;j++) {
                    float t=j/(float)(overlap-1);
                    t=t*t*(3-2*t);
                    for(int ch=0;ch<frame;ch+=2) {
                        int a=source.getShort((cut+j)*frame+ch);
                        int b=source.getShort((cut+j-step)*frame+ch);
                        out.putShort((short)Math.round(a+(b-a)*t));
                    }
                }
                read=cut+overlap-step;
                adjusted+=step;
            }
            out.put(source.slice(read*frame,source.limit()-read*frame));
            return out.flip();
        }

        private static boolean quiet(ByteBuffer data,int i,int frame) {
            for(int c=0;c<frame;c+=2) if(Math.abs(data.getShort(i*frame+c))>120) return false;
            return true;
        }

        @Override public AudioFormat getFormat() { return format; }
        @Override public ByteBuffer read(int size) {
            if(size<=pcm.limit()-cursor) {
                var part=pcm.slice(cursor,size);
                cursor=(cursor+size)%pcm.limit();
                return part;
            }
            ByteBuffer part=ByteBuffer.allocateDirect(size);
            while(part.hasRemaining()) {
                int n=Math.min(part.remaining(),pcm.limit()-cursor);
                part.put(pcm.slice(cursor,n));
                cursor=(cursor+n)%pcm.limit();
            }
            return part.flip();
        }
        @Override public void close() {}
    }
}
