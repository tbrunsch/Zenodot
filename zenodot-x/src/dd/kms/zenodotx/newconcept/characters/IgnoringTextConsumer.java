package dd.kms.zenodotx.newconcept.characters;

public class IgnoringTextConsumer implements TextConsumer
{
	public static final TextConsumer	TEXT_CONSUMER	= new IgnoringTextConsumer();

	@Override
	public String getText() {
		return "";
	}

	@Override
	public void consume(char c) {
		/* do nothing */
	}

	@Override
	public void consume(String s) {
		/* do nothing */
	}
}
