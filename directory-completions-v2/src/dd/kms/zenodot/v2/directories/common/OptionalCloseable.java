package dd.kms.zenodot.v2.directories.common;

import java.io.Closeable;

public interface OptionalCloseable extends Closeable
{
	boolean mustBeClosed();
}
