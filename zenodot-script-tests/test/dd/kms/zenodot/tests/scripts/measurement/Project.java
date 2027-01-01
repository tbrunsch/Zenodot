package dd.kms.zenodot.tests.scripts.measurement;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * A project with measurement data. This is the entry point for scripts.
 */
public class Project
{
	private final String		name;
	private final List<Group>	groups	= new ArrayList<>();

	public Project(String name) {
		this.name = name;
	}

	/** Returns the name. */
	public String getName() {
		return name;
	}

	/** Returns the groups in the order of their creation. The list cannot be changed. */
	public List<Group> getGroups() {
		return Collections.unmodifiableList(groups);
	}

	/** Returns the group with this name. Throws a NoSuchElementException if it does not exist. */
	public Group getGroup(String name) {
		return groups.stream().filter(group -> group.getName().equals(name)).findFirst()
			.orElseThrow(() -> new NoSuchElementException("There is no group '" + name + "'"));
	}

	/** Adds an empty group. Throws an IllegalArgumentException if the project already has a group with this name. */
	public Group createGroup(String name, LocalDateTime startTime) {
		if (groups.stream().anyMatch(group -> group.getName().equals(name))) {
			throw new IllegalArgumentException("There is already a group '" + name + "'");
		}
		Group group = new Group(this, name, startTime);
		groups.add(group);
		return group;
	}

	/** Returns the channels of all groups that the filter accepts. */
	public List<Channel> findChannels(ChannelFilter filter) {
		List<Channel> result = new ArrayList<>();
		for (Group group : groups) {
			for (Channel channel : group.getChannels()) {
				if (filter.accepts(channel)) {
					result.add(channel);
				}
			}
		}
		return result;
	}

	/** Writes all channels to a file. An existing file is overwritten. */
	public void export(String fileName) {
		export(fileName, findChannels(channel -> true));
	}

	/** Writes these channels to a file. An existing file is overwritten. */
	public void export(String fileName, Collection<Channel> channels) {
		// Nothing is written. The tests only check whether the user is asked before.
	}

	/** Returns the name. */
	@Override
	public String toString() {
		return name;
	}

	void remove(Group group) {
		groups.remove(group);
	}
}
