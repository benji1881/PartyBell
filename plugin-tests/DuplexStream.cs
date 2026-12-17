using System;
using System.IO;
using System.IO.Pipelines;
using System.Threading;
using System.Threading.Tasks;

namespace PartyBell;

// Two connected in-memory streams, in place of a network connection.
internal sealed class DuplexStream(Stream reader, Stream writer) : Stream
{
    public static (Stream, Stream) Pair()
    {
        var there = new Pipe();
        var back = new Pipe();
        return (new DuplexStream(there.Reader.AsStream(), back.Writer.AsStream()), new DuplexStream(back.Reader.AsStream(), there.Writer.AsStream()));
    }

    public override bool CanRead => true;
    public override bool CanSeek => false;
    public override bool CanWrite => true;
    public override long Length => throw new NotSupportedException();
    public override long Position { get => throw new NotSupportedException(); set => throw new NotSupportedException(); }

    public override ValueTask<int> ReadAsync(Memory<byte> buffer, CancellationToken token = default) => reader.ReadAsync(buffer, token);
    public override ValueTask WriteAsync(ReadOnlyMemory<byte> buffer, CancellationToken token = default) => writer.WriteAsync(buffer, token);
    public override Task FlushAsync(CancellationToken token) => writer.FlushAsync(token);
    public override int Read(byte[] buffer, int offset, int count) => reader.Read(buffer, offset, count);
    public override void Write(byte[] buffer, int offset, int count) => writer.Write(buffer, offset, count);
    public override void Flush() => writer.Flush();
    public override long Seek(long offset, SeekOrigin origin) => throw new NotSupportedException();
    public override void SetLength(long value) => throw new NotSupportedException();
}
