import './PeopleCounter.css'
import peopleIcon from '../assets/people.png'

function PeopleCounter() {
    return (
        <div className="people-counter">
            <img className="w-[5vh]" src={peopleIcon}></img>

            <span className="people-counter-count">
                1000
            </span>
        </div>
    )
}

export default PeopleCounter;