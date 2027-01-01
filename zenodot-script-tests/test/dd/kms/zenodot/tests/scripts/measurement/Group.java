package dd.kms.zenodot.tests.scripts.measurement;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Function;

/**
 * A group of channels that were recorded together.
 */
public class Group
{
	private final Project		project;
	private final String		name;
	private final LocalDateTime	startTime;
	private final List<Channel>	channels	= new ArrayList<>();

	Group(Project project, String name, LocalDateTime startTime) {
		this.project = project;
		this.name = name;
		this.startTime = startTime;
	}

	/** Returns the name, which is unique within the project. */
	public String getName() {
		return name;
	}

	/** Returns the project that contains the group. */
	public Project getProject() {
		return project;
	}

	/** Returns when the recording started. */
	public LocalDateTime getStartTime() {
		return startTime;
	}

	/** Returns the channels in the order of their creation. The list cannot be changed. */
	public List<Channel> getChannels() {
		return Collections.unmodifiableList(channels);
	}

	/** Returns the channel with this name. Throws a NoSuchElementException if it does not exist. */
	public Channel getChannel(String name) {
		return findChannel(name).orElseThrow(() -> new NoSuchElementException("Group '" + this.name + "' has no channel '" + name + "'"));
	}

	/** Returns the channel with this name, if it exists. */
	public Optional<Channel> findChannel(String name) {
		return channels.stream().filter(channel -> channel.getName().equals(name)).findFirst();
	}

	/** Returns the channels for each key, e.g. groupChannels(Channel::getUnit). The keys have the order in which they occur. */
	public <K> Map<K, List<Channel>> groupChannels(Function<? super Channel, ? extends K> keyFunction) {
		Map<K, List<Channel>> result = new LinkedHashMap<>();
		for (Channel channel : channels) {
			result.computeIfAbsent(keyFunction.apply(channel), key -> new ArrayList<>()).add(channel);
		}
		return result;
	}

	/** Adds a channel. Throws an IllegalArgumentException if the group already has a channel with this name. */
	public Channel createChannel(String name, Unit unit, double sampleRate, double... values) {
		checkNewName(name);
		Channel channel = new Channel(this, name, unit, sampleRate, values);
		channels.add(channel);
		return channel;
	}

	/** Deletes the group with all its channels from the project. This cannot be undone. */
	public void delete() {
		project.remove(this);
	}

	/** Returns the name. */
	@Override
	public String toString() {
		return name;
	}

	void checkNewName(String name) {
		if (findChannel(name).isPresent()) {
			throw new IllegalArgumentException("Group '" + this.name + "' already has a channel '" + name + "'");
		}
	}

	void remove(Channel channel) {
		channels.remove(channel);
	}
}
