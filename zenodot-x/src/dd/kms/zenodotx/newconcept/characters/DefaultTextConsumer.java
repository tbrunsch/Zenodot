package dd.kms.zenodotx.newconcept.characters;

public class DefaultTextConsumer implements TextConsumer
{
	private final StringBuilder	builder	= new StringBuilder();

	@Override
	public String getText() {
		return builder.toString();
	}

	@Override
	public void consume(char c) {
		builder.append(c);
	}

	@Override
	public void consume(String s) {
		builder.append(s);
	}
}
